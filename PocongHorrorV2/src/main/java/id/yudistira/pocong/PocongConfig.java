package id.yudistira.pocong;

/** Semua angka pengaturan hantu. Ubah lalu build ulang. (1 detik = 20 tick) */
public final class PocongConfig {
	private PocongConfig() {}

	// ---- Jadwal teror malam ----
	/** Jeda antar kejadian teror untuk satu pemain (detik). */
	public static final int EVENT_MIN_SECONDS = 40;
	public static final int EVENT_MAX_SECONDS = 110;
	/** Jeda pertama setelah malam tiba / pemain masuk (detik). */
	public static final int FIRST_EVENT_MIN_SECONDS = 20;
	public static final int FIRST_EVENT_MAX_SECONDS = 60;

	/** Peluang pocong mengintip saat pemain mulai tidur (0.0 - 1.0). */
	public static final double SLEEP_EVENT_CHANCE = 0.5;
	/** Peluang chat palsu disusul pocong muncul di depan mata. */
	public static final double CHAT_FOLLOWUP_CHANCE = 0.6;
	/** Kecepatan minimal (blok/tick) yang dianggap "sedang jalan". Jalan biasa = ~0.2 */
	public static final double WALK_SPEED = 0.12;

	// ---- Bobot kejadian saat jalan malam (persen) ----
	public static final int WEIGHT_CHAT = 30;
	public static final int WEIGHT_FRONT = 25;   // sisanya = ngintip dari kejauhan

	// ---- Chat palsu ----
	/** Kalimat pertama = yang utama (70%). */
	public static final String[] CHAT_LINES = {
		"aku di belakang mu",
		"aku di belakang mu",
		"aku di belakang mu",
		"jangan noleh",
		"kamu bisa liat aku?",
	};

	// ---- Ngintip dari kejauhan ----
	public static final double PEEK_MIN_DIST = 16.0;
	public static final double PEEK_MAX_DIST = 26.0;
	/** Berapa lama pemain harus terus menatap sebelum pocong mengejar (tick). */
	public static final int STARE_TICKS_TO_CHASE = 45;
	/** Kalau pemain membuang muka segini lama, pocong pindah (teleport) lebih dekat. */
	public static final int RELOCATE_AFTER_LOOKAWAY_TICKS = 50;
	public static final int PEEK_LIFETIME_TICKS = 20 * 75;

	// ---- Mengejar (melompat) ----
	public static final double HOP_SPEED = 0.60;     // dorongan horizontal per lompatan
	public static final double HOP_HEIGHT = 0.42;    // dorongan vertikal
	public static final int HOP_COOLDOWN_TICKS = 4;  // jeda di tanah antar lompatan
	public static final int CHASE_MAX_TICKS = 20 * 40;
	public static final float CATCH_DAMAGE = 4.0f;
}
