package com.donutauction;

public final class AuctionState {
	public static boolean running;
	public static long endMillis;
	/** Time the auction ran out (0 = not ended). Used to show the SOLD screen for a few seconds. */
	public static long endedAt;
	public static String lastBidder;
	public static double lastAmount;
	public static int bids;

	private AuctionState() {}

	public static void start(int seconds) {
		running = true;
		endedAt = 0;
		endMillis = System.currentTimeMillis() + seconds * 1000L;
		lastBidder = null;
		lastAmount = 0;
		bids = 0;
	}

	public static void stop() {
		running = false;
		endedAt = 0;
	}

	public static void setRemaining(int seconds) {
		if (running) endMillis = System.currentTimeMillis() + seconds * 1000L;
	}

	public static void bid(String player, double amount, int addSeconds) {
		endMillis += addSeconds * 1000L;
		lastBidder = player;
		lastAmount = amount;
		bids++;
	}

	/** Flips to the "ended" state once the countdown reaches zero. */
	public static void update() {
		if (running && System.currentTimeMillis() >= endMillis) {
			running = false;
			endedAt = System.currentTimeMillis();
		}
	}

	public static boolean hasEnded() {
		return endedAt > 0;
	}

	public static long remainingMillis() {
		return Math.max(0, endMillis - System.currentTimeMillis());
	}
}
