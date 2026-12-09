package com.donutauction;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;
import net.minecraft.block.Block;
import net.minecraft.client.MinecraftClient;
import net.minecraft.command.CommandSource;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

public class AuctionClient implements ClientModInitializer {
	public static AuctionConfig CONFIG;
	private static Pattern pattern;
	private static boolean debug;

	private static final String CATEGORY = "key.categories.donutauction";
	public static KeyBinding START_KEY;
	public static KeyBinding STOP_KEY;
	public static KeyBinding MENU_KEY;

	@Override
	public void onInitializeClient() {
		CONFIG = AuctionConfig.load();
		compilePattern(CONFIG.paymentRegex);

		START_KEY = KeyBindingHelper.registerKeyBinding(
			new KeyBinding("key.donutauction.start", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_PERIOD, CATEGORY));
		STOP_KEY = KeyBindingHelper.registerKeyBinding(
			new KeyBinding("key.donutauction.stop", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_COMMA, CATEGORY));
		MENU_KEY = KeyBindingHelper.registerKeyBinding(
			new KeyBinding("key.donutauction.menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, CATEGORY));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (MENU_KEY.wasPressed()) {
				client.setScreen(new AuctionScreen(null));
			}
			while (START_KEY.wasPressed()) {
				AuctionState.update();
				if (client.player == null) continue;
				if (AuctionState.running) {
					client.player.sendMessage(Text.literal("Auction already running").formatted(Formatting.RED), true);
				} else {
					AuctionState.start(CONFIG.startSeconds);
					client.player.sendMessage(Text.literal("Auction started: " + CONFIG.startSeconds + "s").formatted(Formatting.GREEN), true);
				}
			}
			while (STOP_KEY.wasPressed()) {
				AuctionState.stop();
				if (client.player != null) {
					client.player.sendMessage(Text.literal("Auction stopped").formatted(Formatting.GRAY), true);
				}
			}
		});

		HudRenderCallback.EVENT.register(AuctionHud::render);
		ClientReceiveMessageEvents.GAME.register(AuctionClient::onGameMessage);
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> registerCommands(dispatcher));
	}

	// ---------------------------------------------------------------- chat

	private static void onGameMessage(Text message, boolean overlay) {
		if (overlay) return;
		String raw = message.getString();
		MinecraftClient mc = MinecraftClient.getInstance();

		if (debug) {
			mc.inGameHud.getChatHud().addMessage(Text.literal("[auction debug] " + raw).formatted(Formatting.DARK_GRAY));
		}

		AuctionState.update();
		if (!AuctionState.running) return;

		Matcher m = pattern.matcher(raw);
		if (!m.find()) return;
		double amount = parseAmount(m.group(2));
		if (amount <= 0) return;
		handleBid(m.group(1), amount);
	}

	private static void handleBid(String player, double amount) {
		AuctionState.bid(player, amount, CONFIG.bidSeconds);
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player != null) {
			mc.player.playSound(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
		}
	}

	/** Parses "1,500", "2.5k", "3m", "1b" into a number. Returns -1 if it can't be read. */
	static double parseAmount(String s) {
		try {
			s = s.replace(",", "").trim();
			if (s.isEmpty()) return -1;
			double mult = 1;
			char last = Character.toLowerCase(s.charAt(s.length() - 1));
			switch (last) {
				case 'k' -> mult = 1e3;
				case 'm' -> mult = 1e6;
				case 'b' -> mult = 1e9;
				default -> {}
			}
			if (mult != 1) s = s.substring(0, s.length() - 1);
			return Double.parseDouble(s) * mult;
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	private static void compilePattern(String regex) {
		try {
			pattern = Pattern.compile(regex);
		} catch (PatternSyntaxException e) {
			pattern = Pattern.compile(AuctionConfig.DEFAULT_REGEX);
		}
	}

	// ------------------------------------------------------------ commands

	private static void registerCommands(CommandDispatcher<FabricClientCommandSource> d) {
		d.register(literal("auction")
			.executes(c -> status(c.getSource()))
			.then(literal("start")
				.executes(c -> start(c.getSource(), CONFIG.startSeconds))
				.then(argument("seconds", IntegerArgumentType.integer(1, 86400))
					.executes(c -> start(c.getSource(), IntegerArgumentType.getInteger(c, "seconds")))))
			.then(literal("stop").executes(c -> {
				AuctionState.stop();
				msg(c.getSource(), "Auction stopped.", Formatting.GRAY);
				return 1;
			}))
			.then(literal("time")
				.then(argument("seconds", IntegerArgumentType.integer(1, 86400)).executes(c -> {
					AuctionState.update();
					if (!AuctionState.running) {
						msg(c.getSource(), "No auction running. Use /auction start first.", Formatting.RED);
						return 0;
					}
					int sec = IntegerArgumentType.getInteger(c, "seconds");
					AuctionState.setRemaining(sec);
					msg(c.getSource(), "Countdown set to " + sec + "s.", Formatting.GREEN);
					return 1;
				})))
			.then(literal("duration")
				.then(argument("seconds", IntegerArgumentType.integer(1, 86400)).executes(c -> {
					CONFIG.startSeconds = IntegerArgumentType.getInteger(c, "seconds");
					CONFIG.save();
					msg(c.getSource(), "Default countdown is now " + CONFIG.startSeconds + "s.", Formatting.GREEN);
					return 1;
				})))
			.then(literal("bidtime")
				.then(argument("seconds", IntegerArgumentType.integer(0, 600)).executes(c -> {
					CONFIG.bidSeconds = IntegerArgumentType.getInteger(c, "seconds");
					CONFIG.save();
					msg(c.getSource(), "Each bid now adds " + CONFIG.bidSeconds + "s.", Formatting.GREEN);
					return 1;
				})))
			.then(literal("size")
				.then(argument("pixels", IntegerArgumentType.integer(8, 64)).executes(c -> {
					CONFIG.tileSize = IntegerArgumentType.getInteger(c, "pixels");
					CONFIG.save();
					msg(c.getSource(), "Block tile size set to " + CONFIG.tileSize + "px.", Formatting.GREEN);
					return 1;
				})))
			.then(literal("block")
				.then(argument("block", StringArgumentType.greedyString())
					.suggests((ctx, b) -> CommandSource.suggestIdentifiers(Registries.BLOCK.getIds(), b))
					.executes(c -> setBlock(c.getSource(), StringArgumentType.getString(c, "block")))))
			.then(literal("regex")
				.then(argument("pattern", StringArgumentType.greedyString()).executes(c -> setRegex(c.getSource(), StringArgumentType.getString(c, "pattern")))))
			.then(literal("debug").executes(c -> {
				debug = !debug;
				msg(c.getSource(), "Debug " + (debug ? "ON - every server message is echoed so you can see the payment format." : "OFF"), Formatting.YELLOW);
				return 1;
			}))
			.then(literal("test")
				.executes(c -> test(c.getSource(), "1000"))
				.then(argument("amount", StringArgumentType.word()).executes(c -> test(c.getSource(), StringArgumentType.getString(c, "amount")))))
		);
	}

	private static int start(FabricClientCommandSource src, int seconds) {
		AuctionState.start(seconds);
		msg(src, "Auction started: " + seconds + "s. Each bid adds " + CONFIG.bidSeconds + "s.", Formatting.GREEN);
		return 1;
	}

	/** Returns the block's id if it exists and can be drawn as an item, otherwise null. */
	static Identifier parseBlock(String input) {
		Identifier id = Identifier.tryParse(input.trim());
		if (id == null || !Registries.BLOCK.containsId(id)) return null;
		Block b = Registries.BLOCK.get(id);
		return b.asItem() == Items.AIR ? null : id;
	}

	private static int setBlock(FabricClientCommandSource src, String input) {
		Identifier id = parseBlock(input);
		if (id == null) {
			msg(src, "Unknown block (or it can't be drawn): " + input, Formatting.RED);
			return 0;
		}
		CONFIG.block = id.toString();
		CONFIG.save();
		msg(src, "Auction block set to " + id + ".", Formatting.GREEN);
		return 1;
	}

	private static int setRegex(FabricClientCommandSource src, String regex) {
		try {
			Pattern p = Pattern.compile(regex);
			if (p.matcher("").groupCount() < 2) {
				msg(src, "Regex needs 2 capture groups: (player) and (amount).", Formatting.RED);
				return 0;
			}
			pattern = p;
			CONFIG.paymentRegex = regex;
			CONFIG.save();
			msg(src, "Payment regex updated.", Formatting.GREEN);
			return 1;
		} catch (PatternSyntaxException e) {
			msg(src, "Invalid regex: " + e.getDescription(), Formatting.RED);
			return 0;
		}
	}

	private static int test(FabricClientCommandSource src, String amountText) {
		AuctionState.update();
		if (!AuctionState.running) {
			msg(src, "No auction running. Use /auction start first.", Formatting.RED);
			return 0;
		}
		double amount = parseAmount(amountText);
		if (amount <= 0) {
			msg(src, "Couldn't read amount: " + amountText, Formatting.RED);
			return 0;
		}
		handleBid("TestPlayer", amount);
		msg(src, "Fake bid of $" + AuctionHud.money(amount) + " added.", Formatting.GRAY);
		return 1;
	}

	private static int status(FabricClientCommandSource src) {
		msg(src, "Donut Auction - block: " + CONFIG.block + ", default " + CONFIG.startSeconds + "s, +" + CONFIG.bidSeconds + "s per bid", Formatting.GOLD);
		msg(src, "/auction start [seconds] | stop | time <seconds> | duration <s> | bidtime <s>", Formatting.GRAY);
		msg(src, "/auction block <block> | size <px> | regex <pattern> | debug | test [amount]", Formatting.GRAY);
		return 1;
	}

	private static void msg(FabricClientCommandSource src, String text, Formatting color) {
		src.sendFeedback(Text.literal(text).formatted(color));
	}
}
