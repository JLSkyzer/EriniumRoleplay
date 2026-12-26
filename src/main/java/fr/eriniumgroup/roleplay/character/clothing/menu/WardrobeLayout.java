package fr.eriniumgroup.roleplay.character.clothing.menu;

import fr.eriniumgroup.roleplay.character.clothing.ClothingSlot;

/**
 * Où se trouve chaque chose dans la garde-robe, sans Minecraft : le menu y place ses cases, l'écran y dessine. Les
 * vêtements sont à gauche du personnage, les accessoires à droite, de la tête aux pieds ; l'inventaire est dessous.
 * Tout tient dans la plus petite interface du jeu (320 × 240), à toutes les échelles.
 */
public final class WardrobeLayout {

    public static final int WIDTH = 232;
    public static final int HEIGHT = 232;

    /** Un rectangle, en pixels d'interface depuis le coin du panneau. */
    public record Box(int x, int y, int width, int height) {

        public boolean overlaps(Box other) {
            return x < other.x + other.width && other.x < x + width
                    && y < other.y + other.height && other.y < y + height;
        }

        public boolean within(Box other) {
            return x >= other.x && y >= other.y && x + width <= other.x + other.width
                    && y + height <= other.y + other.height;
        }

        /** Pour un point de l'écran, le panneau étant en ({@code left}, {@code top}). */
        public boolean contains(double px, double py, int left, int top) {
            return px >= left + x && px < left + x + width && py >= top + y && py < top + y + height;
        }
    }

    /** Le coin de l'objet d'une case (16 × 16) ; son cadre déborde d'un pixel de chaque côté. */
    public record Cell(int x, int y) {
        public Box box() {
            return new Box(x - 1, y - 1, 18, 18);
        }
    }

    /** Le personnage en tenue, entre les vêtements et les accessoires. */
    public static final Box PREVIEW = new Box(47, 18, 138, 123);
    /** Le retour à l'inventaire, dans le bandeau du titre. */
    public static final Box RETURN_BUTTON = new Box(WIDTH - 23, 2, 16, 15);

    private static final int FIRST_ROW = 19;
    private static final int ROW_PITCH = 21;
    private static final int[] COLUMNS = {8, 28, 188, 208};
    private static final int INVENTORY_LEFT = (WIDTH - 9 * 18) / 2 + 1;
    private static final int INVENTORY_TOP = 151;
    private static final int HOTBAR_TOP = 209;
    /** Les pieds du plus grand chapeau sont à un peu plus de 2,2 blocs du sol. */
    private static final float VISIBLE_BLOCKS = 2.3f;

    private WardrobeLayout() {
    }

    public static Cell slot(ClothingSlot slot) {
        return switch (slot) {
            // Les vêtements : deux colonnes à gauche.
            case HAT -> at(0, 0);
            case SCARF -> at(1, 0);
            case UNDERSHIRT -> at(0, 1);
            case TOP -> at(1, 1);
            case VEST -> at(0, 2);
            case JACKET -> at(1, 2);
            case BELT -> at(0, 3);
            case GLOVES -> at(1, 3);
            case BOTTOMS -> at(0, 4);
            case SOCKS -> at(0, 5);
            case SHOES -> at(1, 5);
            // Les accessoires : deux colonnes à droite. Le poignet droit du personnage, qui nous fait face, à gauche.
            case HAIR_ACCESSORY -> at(2, 0);
            case GLASSES -> at(3, 0);
            case EARS -> at(2, 1);
            case FACE_MASK -> at(3, 1);
            case NECKLACE -> at(2, 2);
            case BADGE -> at(3, 2);
            case BAG -> at(2, 3);
            case HIP -> at(3, 3);
            case RIGHT_WRIST -> at(2, 4);
            case LEFT_WRIST -> at(3, 4);
            case RING -> at(2, 5);
        };
    }

    public static Cell inventory(int row, int column) {
        return new Cell(INVENTORY_LEFT + column * 18, INVENTORY_TOP + row * 18);
    }

    public static Cell hotbar(int column) {
        return new Cell(INVENTORY_LEFT + column * 18, HOTBAR_TOP);
    }

    /** Pixels par bloc du personnage de l'aperçu. */
    public static int previewScale() {
        return (int) (PREVIEW.height() / VISIBLE_BLOCKS);
    }

    /** La hauteur des pieds du personnage de l'aperçu, depuis le haut du panneau. */
    public static int previewFeet() {
        return PREVIEW.y() + PREVIEW.height() - 5;
    }

    private static Cell at(int column, int row) {
        return new Cell(COLUMNS[column], FIRST_ROW + row * ROW_PITCH);
    }
}
