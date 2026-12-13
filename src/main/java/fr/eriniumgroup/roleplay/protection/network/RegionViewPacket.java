package fr.eriniumgroup.roleplay.protection.network;

import fr.eriniumgroup.roleplay.protection.logic.RegionShape;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/** Serveur vers client : les régions que le joueur a le droit de voir autour de lui. */
public record RegionViewPacket(ResourceLocation dimension, List<RegionShape> regions) {

    public void encode(FriendlyByteBuf buf) {
        buf.writeResourceLocation(dimension);
        buf.writeCollection(regions, (out, shape) -> {
            out.writeUtf(shape.id());
            out.writeInt(shape.priority());
            out.writeEnum(shape.kind());
            out.writeInt(shape.minY());
            out.writeInt(shape.maxY());
            out.writeCollection(shape.points(), (points, column) -> {
                points.writeInt(column.x());
                points.writeInt(column.z());
            });
        });
    }

    public static RegionViewPacket decode(FriendlyByteBuf buf) {
        return new RegionViewPacket(buf.readResourceLocation(), buf.readList(in -> new RegionShape(
                in.readUtf(), in.readInt(), in.readEnum(RegionShape.Kind.class), in.readInt(), in.readInt(),
                in.readList(points -> new RegionShape.Column(points.readInt(), points.readInt())))));
    }
}
