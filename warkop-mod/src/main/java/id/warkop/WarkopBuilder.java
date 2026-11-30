package id.warkop;

import net.minecraft.block.Blocks;
import net.minecraft.block.LanternBlock;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

/** Bangun warkop kecil (7x5) + spawn NPC villager. Origin = pojok warkop. */
public class WarkopBuilder {

    public static void build(ServerWorld w, BlockPos o, int type, boolean palsu) {
        // bersihin area
        for (int x = 0; x <= 6; x++)
            for (int z = 0; z <= 4; z++) {
                w.setBlockState(o.add(x, -1, z), Blocks.SPRUCE_PLANKS.getDefaultState());
                for (int y = 0; y <= 4; y++) w.setBlockState(o.add(x, y, z), Blocks.AIR.getDefaultState());
            }
        // tiang + atap
        int[][] posts = {{0, 0}, {6, 0}, {0, 4}, {6, 4}};
        for (int[] p : posts)
            for (int y = 0; y <= 2; y++) w.setBlockState(o.add(p[0], y, p[1]), Blocks.OAK_FENCE.getDefaultState());
        for (int x = 0; x <= 6; x++)
            for (int z = 0; z <= 4; z++) w.setBlockState(o.add(x, 3, z), Blocks.OAK_PLANKS.getDefaultState());
        // gerobak / meja
        for (int x = 2; x <= 4; x++) w.setBlockState(o.add(x, 0, 1), Blocks.OAK_PLANKS.getDefaultState());
        // bangku panjang
        for (int x = 1; x <= 5; x++) w.setBlockState(o.add(x, 0, 3), Blocks.OAK_SLAB.getDefaultState());
        // lampu: palsu = nggak ada lampu sama sekali, warkop 3 = lampu redup (soul lantern)
        if (!palsu) {
            var lamp = (type == 3 ? Blocks.SOUL_LANTERN : Blocks.LANTERN).getDefaultState();
            w.setBlockState(o.add(3, 2, 2), lamp.with(LanternBlock.HANGING, true));
        }

        // NPC
        npc(w, o, 3.5, 0, 0.5, "Ibu Warkop", "warkop_ibu", palsu ? "warkop_t1" : "warkop_t" + type, palsu ? "warkop_palsu" : "warkop_asli");
        if (palsu) return; // warkop palsu sepi: cuma ibu warkop
        switch (type) {
            case 1 -> {
                npc(w, o, 1.5, 0.5, 3.5, "Bang Ojek", "warkop_npc_ojek", "warkop_t1");
                npc(w, o, 4.5, 0.5, 3.5, "Anak Muda", "warkop_npc_anak_muda", "warkop_t1");
            }
            case 2 -> {
                npc(w, o, 1.5, 0.5, 3.5, "Pak Hansip", "warkop_npc_hansip", "warkop_t2");
                npc(w, o, 3.5, 0.5, 3.5, "Bapak Catur", "warkop_npc_bapak_catur", "warkop_t2");
                npc(w, o, 5.5, 0.5, 3.5, "Bapak Catur", "warkop_npc_bapak_catur", "warkop_t2");
            }
            default -> npc(w, o, 3.5, 0.5, 3.5, "Anak Muda", "warkop_npc_anak_muda", "warkop_t3");
        }
    }

    private static void npc(ServerWorld w, BlockPos o, double x, double y, double z, String name, String... tags) {
        VillagerEntity v = EntityType.VILLAGER.create(w);
        if (v == null) return;
        v.refreshPositionAndAngles(o.getX() + x, o.getY() + y, o.getZ() + z, 0f, 0f);
        v.setAiDisabled(true);
        v.setInvulnerable(true);
        v.setPersistent();
        v.setSilent(true);
        v.setCustomName(Text.literal(name));
        v.setCustomNameVisible(true);
        for (String t : tags) v.addCommandTag(t);
        w.spawnEntity(v);
    }
}
