package fr.eriniumgroup.roleplay.dev;

import fr.eriniumgroup.roleplay.character.appearance.Appearance;
import fr.eriniumgroup.roleplay.character.client.PortraitPlayer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.vehicle.Boat;

import javax.annotation.Nullable;

/**
 * Un habitant que le banc pose dans le monde, chez ce client seulement, figé dans une pose : debout, en marche, accroupi
 * ou assis. Comme un vrai joueur, ses textures sont nettes de près et réduites de loin.
 */
final class Mannequin extends PortraitPlayer {

    /** Amplitude d'une marche : les jambes à 26 degrés, comme sur les planches du pack. */
    private static final float STRIDE = 0.324f;

    @Nullable
    private Boat seat;

    Mannequin(ClientLevel level, Appearance appearance) {
        super(level, appearance);
    }

    void place(double x, double y, double z, float yaw) {
        moveTo(x, y, z, yaw, 0);
        yBodyRot = yBodyRotO = yHeadRot = yHeadRotO = yaw;
    }

    void walking() {
        // La position de la marche s'arrête près d'un sommet du balancement : la pose ne tremble pas.
        for (int i = 0; i < 30; i++) {
            walkAnimation.update(STRIDE, 1);
        }
    }

    void crouching() {
        setPose(Pose.CROUCHING);
    }

    /** Assis : le jeu plie les jambes de qui a une monture ; la barque n'est pas posée dans le monde. */
    void sitting() {
        seat = new Boat(level(), getX(), getY(), getZ());
        seat.setYRot(getYRot());
    }

    @Override
    public boolean isPassenger() {
        return seat != null;
    }

    @Override
    public Entity getVehicle() {
        return seat;
    }

    @Override
    public void tick() {
        // Figé : ni interpolation ni marche.
    }

    @Override
    protected boolean sharp() {
        return distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) < 100;
    }
}
