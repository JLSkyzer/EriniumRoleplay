package fr.eriniumgroup.roleplay.dev.gametest;

import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldguard.protection.managers.RegionManager;
import com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import fr.eriniumgroup.roleplay.protection.ProtectionFeature;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;

/** Une region posee pour la duree d'un essai (positions relatives au gabarit), retiree a la fermeture. */
final class RegionFixture implements AutoCloseable {

    private final RegionManager regions;
    private final ProtectedRegion region;

    private RegionFixture(RegionManager regions, ProtectedRegion region) {
        this.regions = regions;
        this.region = region;
    }

    static RegionFixture define(GameTestHelper helper, String id, BlockPos min, BlockPos max) {
        RegionManager regions = ProtectionFeature.regions(helper.getLevel());
        helper.assertTrue(regions != null, "regions non chargees");
        ProtectedRegion region = new ProtectedCuboidRegion(id, vector(helper, min), vector(helper, max));
        regions.addRegion(region);
        return new RegionFixture(regions, region);
    }

    ProtectedRegion region() {
        return region;
    }

    private static BlockVector3 vector(GameTestHelper helper, BlockPos relative) {
        BlockPos pos = helper.absolutePos(relative);
        return BlockVector3.at(pos.getX(), pos.getY(), pos.getZ());
    }

    @Override
    public void close() {
        regions.removeRegion(region.getId());
    }
}
