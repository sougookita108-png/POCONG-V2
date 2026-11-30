package id.warkop;

import com.mojang.brigadier.CommandDispatcher;
import id.yudistira.pocong.PocongEntity;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

import java.util.*;

import static net.minecraft.server.command.CommandManager.literal;

public class WarkopMod implements ModInitializer {
    public static final int HARGA = 25;
    private static final int COOLDOWN_TICKS = 600; // 30 detik
    private static final Random RNG = new Random();

    private record Task(long due, Runnable run) {}
    private static final List<Task> TASKS = new ArrayList<>();
    private static final Map<UUID, Long> COOLDOWN = new HashMap<>();

    // ---------- dialog NPC (key = role + "_" + tipe warkop) ----------
    private static final Map<String, String[]> DIALOG = new HashMap<>();
    static {
        DIALOG.put("ojek_1", new String[]{
                "Sepi penumpang, Mas. Dari tadi cuma ngopi doang, lama-lama modal habis buat kopi.",
                "Mas mau ke mana? Kalau lewat kuburan sana, mending siang aja. Saya mah ogah malam-malam.",
                "Temen saya kemarin narik malam, balik-balik pucet. Katanya penumpangnya nggak turun-turun.",
                "Hati-hati, Mas, kalau ada warkop sepi banget jam segini, jangan mampir."});
        DIALOG.put("anak_muda_1", new String[]{
                "Sinyal di sini lumayan, Mas. Tapi kalau udah mau tengah malam sering ilang sendiri, aneh.",
                "Bro, lo percaya pocong nggak? Gue sih nggak, tapi gue juga nggak berani lewat sana sendirian."});
        DIALOG.put("hansip_2", new String[]{
                "Malam, Mas. Bukan orang sini ya? Lewat jam dua belas jangan ambil jalan pintas ke kuburan.",
                "Dua minggu lalu ada warga lihat putih-putih lompat di dekat warkop ujung sana. Tanahnya basah, padahal nggak hujan.",
                "Kalau ada yang manggil nama Mas dari belakang, jangan noleh. Titik."});
        DIALOG.put("bapak_catur_2", new String[]{
                "Skak! Hahaha, kuda kamu mati, Pak.",
                "Ah curang! Tadi kamu geser pion pas saya nengok.",
                "Kamu denger nggak suara tok-tok-tok di atap semalem? ...Hush, lanjut main aja."});
        DIALOG.put("anak_muda_3", new String[]{
                "...",
                "...Dingin ya, Mas.",
                "Saya nunggu ojek. Udah lama banget."});
    }

    @Override
    public void onInitialize() {
        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (world.isClient() || hand != Hand.MAIN_HAND || !(player instanceof ServerPlayerEntity sp)) return ActionResult.PASS;
            Set<String> tags = entity.getCommandTags();
            if (tags.contains("warkop_ibu")) {
                interactIbu(sp, (MobEntity) entity, tags);
                return ActionResult.SUCCESS;
            }
            for (String t : tags) {
                if (t.startsWith("warkop_npc_")) {
                    npcTalk(sp, entity, t.substring("warkop_npc_".length()), tags);
                    return ActionResult.SUCCESS;
                }
            }
            return ActionResult.PASS;
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            long now = server.getTicks();
            Iterator<Task> it = TASKS.iterator();
            List<Runnable> due = new ArrayList<>();
            while (it.hasNext()) {
                Task t = it.next();
                if (t.due() <= now) { due.add(t.run()); it.remove(); }
            }
            due.forEach(Runnable::run);
        });

        CommandRegistrationCallback.EVENT.register((d, reg, env) -> registerCommands(d));
    }

    // ---------- command: /warkop build <1|2|3|palsu> ----------
    private static void registerCommands(CommandDispatcher<ServerCommandSource> d) {
        var build = literal("build");
        for (String n : new String[]{"1", "2", "3", "palsu"}) {
            build.then(literal(n).executes(ctx -> {
                ServerCommandSource src = ctx.getSource();
                ServerWorld w = src.getWorld();
                BlockPos o = BlockPos.ofFloored(src.getPosition()).add(2, 0, 2);
                boolean palsu = n.equals("palsu");
                WarkopBuilder.build(w, o, palsu ? 1 : Integer.parseInt(n), palsu);
                src.sendFeedback(() -> Text.literal("Warkop " + n + " dibangun di " + o.toShortString()), true);
                return 1;
            }));
        }
        d.register(literal("warkop").requires(s -> s.hasPermissionLevel(2)).then(build));
    }

    // ---------- interaksi ----------
    private static void interactIbu(ServerPlayerEntity sp, MobEntity ibu, Set<String> tags) {
        boolean palsu = tags.contains("warkop_palsu");
        int type = tags.contains("warkop_t3") ? 3 : tags.contains("warkop_t2") ? 2 : 1;

        ItemStack held = sp.getMainHandStack();
        if (palsu && (held.isIn(ItemTags.FLOWERS) || held.isOf(Items.SUGAR))) {
            expose(sp, ibu);
            return;
        }
        String hi = switch (type) {
            case 1 -> "Eh, Mas! Mau kopi apa teh? Gorengan masih anget nih.";
            case 2 -> "Duduk sini, Mas, dingin di luar. Mau pesen apa?";
            default -> "Silakan, Mas... kopi? Ibu bikinin, tapi diminum di sini aja ya.";
        };
        say(sp, "Ibu Warkop", hi);
        sp.openHandledScreen(new SimpleNamedScreenHandlerFactory(
                (id, inv, p) -> new WarkopScreen(id, inv, sp, ibu, type, palsu),
                Text.literal("Warkop - semua " + HARGA + " coal")));
    }

    private static void npcTalk(ServerPlayerEntity sp, Entity npc, String role, Set<String> tags) {
        int type = tags.contains("warkop_t3") ? 3 : tags.contains("warkop_t2") ? 2 : 1;
        String[] lines = DIALOG.get(role + "_" + type);
        if (lines == null) return;
        say(sp, npc.getName().getString(), lines[RNG.nextInt(lines.length)]);
    }

    /** Dipanggil dari menu saat pemain klik item. */
    public static void order(ServerPlayerEntity sp, MobEntity ibu, int type, boolean palsu, String item) {
        MinecraftServer server = sp.getServer();
        if (server == null) return;
        long now = server.getTicks();
        Long until = COOLDOWN.get(sp.getUuid());
        if (until != null && until > now) {
            sp.closeHandledScreen();
            say(sp, "Ibu Warkop", "Sabar, Mas, pesanan tadi belum kelar.");
            return;
        }
        if (!pay(sp)) {
            sp.closeHandledScreen();
            say(sp, "Ibu Warkop", "Duitnya kurang, Mas. Cari lagi sana di tambang.");
            return;
        }
        sp.closeHandledScreen();
        COOLDOWN.put(sp.getUuid(), now + COOLDOWN_TICKS);
        say(sp, "Ibu Warkop", type == 3 && !palsu ? "Ini, Mas... masih panas. Jangan nengok ke belakang ya."
                : "Tunggu ya, Mas, Ibu bikinin dulu.");

        int delay = 60 + RNG.nextInt(41); // 3-5 detik

        if (palsu) {
            // pesanan nggak pernah jadi -> ibu berubah jadi pocong
            later(server, delay, () -> {
                if (!ibu.isAlive() || sp.isRemoved()) return;
                ServerWorld w = sp.getServerWorld();
                Vec3d pos = ibu.getPos();
                ibu.discard();
                w.playSound(null, pos.x, pos.y, pos.z, SoundEvents.ENTITY_ELDER_GUARDIAN_CURSE, SoundCategory.HOSTILE, 1.5f, 0.6f);
                say(sp, "Ibu Warkop", "Lho, kok pergi, Mas? Kopinya belum jadi...");
                spawnPocong(w, pos, PocongEntity.STATE_CHASE, sp);
            });
            return;
        }
        later(server, delay, () -> {
            if (sp.isRemoved()) return;
            deliver(sp, type, item);
        });
    }

    private static void deliver(ServerPlayerEntity sp, int type, String item) {
        double mul = type == 3 ? 1.5 : 1.0;
        boolean risky = false;
        switch (item) {
            case "kopi" -> { sp.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, (int) (3600 * mul), 0)); risky = type == 3; }
            case "teh" -> sp.addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, 400, 0));
            case "mie" -> { sp.getHungerManager().add(8, 0.8f); }
            default -> { // menu khas
                switch (type) {
                    case 1 -> sp.getHungerManager().add(6, 0.6f);
                    case 2 -> sp.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 4800, 0));
                    default -> {
                        sp.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 8400, 0));
                        sp.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 2400, 0));
                        risky = true;
                    }
                }
            }
        }
        sp.getServerWorld().playSound(null, sp.getBlockPos(), SoundEvents.ENTITY_GENERIC_DRINK, SoundCategory.PLAYERS, 1f, 1f);
        say(sp, "Ibu Warkop", type == 3 ? "Hati-hati... jangan nengok ya." : "Makasih, Mas, hati-hati di jalan.");

        // risiko warkop 3: 25% pocong ngintip dari jauh
        if (risky && RNG.nextFloat() < 0.25f) {
            ServerWorld w = sp.getServerWorld();
            double a = RNG.nextDouble() * Math.PI * 2;
            BlockPos bp = BlockPos.ofFloored(sp.getX() + Math.cos(a) * 18, sp.getY(), sp.getZ() + Math.sin(a) * 18);
            BlockPos top = w.getTopPosition(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, bp);
            spawnPocong(w, Vec3d.ofBottomCenter(top), PocongEntity.STATE_PEEK, sp);
        }
    }

    /** Pemain pakai kembang / gula (garam) ke ibu warkop palsu. */
    private static void expose(ServerPlayerEntity sp, MobEntity ibu) {
        ServerWorld w = sp.getServerWorld();
        Vec3d pos = ibu.getPos();
        ibu.discard();
        w.playSound(null, pos.x, pos.y, pos.z, SoundEvents.ENTITY_ELDER_GUARDIAN_CURSE, SoundCategory.HOSTILE, 1.5f, 0.5f);
        say(sp, "Ibu Warkop", "Aaarrgh... kok ketahuan...");
        spawnPocong(w, pos, PocongEntity.STATE_SCARED, sp);
        w.spawnEntity(new ItemEntity(w, pos.x, pos.y + 0.5, pos.z, new ItemStack(Items.WHITE_WOOL, 2)));
        w.spawnEntity(new ItemEntity(w, pos.x, pos.y + 0.5, pos.z, new ItemStack(Items.EMERALD, 1)));
    }

    // ---------- util ----------
    private static void spawnPocong(ServerWorld w, Vec3d pos, int state, ServerPlayerEntity target) {
        PocongEntity.spawn(w, pos, state, target);
    }

    static boolean lateNight(World w) { // jam 23:00 - 05:00 in-game
        long t = w.getTimeOfDay() % 24000;
        return t >= 17000 && t < 23000;
    }

    private static boolean pay(ServerPlayerEntity sp) {
        var inv = sp.getInventory();
        int have = 0;
        for (ItemStack s : inv.main) if (s.isOf(Items.COAL)) have += s.getCount();
        if (have < HARGA) return false;
        int left = HARGA;
        for (ItemStack s : inv.main) {
            if (left <= 0) break;
            if (s.isOf(Items.COAL)) {
                int take = Math.min(left, s.getCount());
                s.decrement(take);
                left -= take;
            }
        }
        inv.markDirty();
        return true;
    }

    private static void say(ServerPlayerEntity sp, String who, String msg) {
        sp.sendMessage(Text.literal("§6" + who + "§r: " + msg), false);
    }

    private static void later(MinecraftServer s, int ticks, Runnable r) {
        TASKS.add(new Task(s.getTicks() + ticks, r));
    }
}
