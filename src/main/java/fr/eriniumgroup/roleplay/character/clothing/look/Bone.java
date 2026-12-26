package fr.eriniumgroup.roleplay.character.clothing.look;

/**
 * Les os des volumes du pack : leur pivot et la boîte du membre, en pixels de modèle du pack (x vers la gauche du joueur,
 * y vers le haut depuis les pieds, z vers l'arrière). {@code skirt_front} et {@code skirt_back} n'existent pas dans le
 * modèle du joueur : ce sont les pans des jupes et des manteaux, à la hanche.
 */
public enum Bone {
    HEAD("head", 0, 24, 0, -4, 32),
    BODY("body", 0, 24, 0, -2, 24),
    RIGHT_ARM("right_arm", -5, 22, 0, -2, 24),
    LEFT_ARM("left_arm", 5, 22, 0, -2, 24),
    RIGHT_LEG("right_leg", -1.9, 12, 0, -2, 12),
    LEFT_LEG("left_leg", 1.9, 12, 0, -2, 12),
    SKIRT_FRONT("skirt_front", 0, 12, 0, Double.NaN, Double.NaN),
    SKIRT_BACK("skirt_back", 0, 12, 0, Double.NaN, Double.NaN);

    private final String id;
    private final double pivotX;
    private final double pivotY;
    private final double pivotZ;
    private final double front;
    private final double top;

    Bone(String id, double pivotX, double pivotY, double pivotZ, double front, double top) {
        this.id = id;
        this.pivotX = pivotX;
        this.pivotY = pivotY;
        this.pivotZ = pivotZ;
        this.front = front;
        this.top = top;
    }

    public static Bone byId(String id) {
        for (Bone bone : values()) {
            if (bone.id.equals(id)) {
                return bone;
            }
        }
        throw new IllegalArgumentException("os inconnu : " + id);
    }

    public double pivotX() {
        return pivotX;
    }

    public double pivotY() {
        return pivotY;
    }

    public double pivotZ() {
        return pivotZ;
    }

    /** La face avant du membre ; {@code NaN} pour un pan de jupe, qui n'en a pas. */
    public double front() {
        return front;
    }

    /** Le haut du membre. */
    public double top() {
        return top;
    }
}
