package com.donutauction;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class AuctionConfig {
	public static final String DEFAULT_REGEX = "^(\\w{1,16}) paid you \\$([\\d,.]+[kKmMbB]?)";

	/** Block shown around the screen edge. */
	public String block = "minecraft:gold_block";
	/** Default countdown when you run /auction start. */
	public int startSeconds = 60;
	/** Seconds added to the countdown for every bid. */
	public int bidSeconds = 5;
	/** Size in pixels of each block tile around the screen. */
	public int tileSize = 24;
	/** Regex for the payment chat message. Group 1 = player, group 2 = amount. */
	public String paymentRegex = DEFAULT_REGEX;

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private static Path path() {
		return FabricLoader.getInstance().getConfigDir().resolve("donut-auction.json");
	}

	public static AuctionConfig load() {
		Path p = path();
		if (Files.exists(p)) {
			try {
				AuctionConfig c = GSON.fromJson(Files.readString(p), AuctionConfig.class);
				if (c != null) return c;
			} catch (Exception ignored) {
				// fall through to defaults
			}
		}
		AuctionConfig c = new AuctionConfig();
		c.save();
		return c;
	}

	public void save() {
		try {
			Files.writeString(path(), GSON.toJson(this));
		} catch (IOException ignored) {
		}
	}
}
