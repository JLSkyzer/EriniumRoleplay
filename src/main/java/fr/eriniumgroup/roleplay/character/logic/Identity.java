package fr.eriniumgroup.roleplay.character.logic;

/**
 * L'état civil d'un personnage.
 *
 * @param birthDate au format {@code AAAA-MM-JJ}
 * @param height    en centimètres, sans effet sur le modèle
 */
public record Identity(String firstName, String lastName, String birthDate, String birthPlace, int height) {
}
