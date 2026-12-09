package fr.corpusmots.vocabulaire.service;

import java.util.UUID;

/**
 * Image créée par la validation d'une paire d'Import (story 5.4) : son identifiant, le Sens qu'elle illustre et le Mot
 * de ce Sens.
 */
public record ImageImportVue(UUID imageId, UUID sensId, UUID motId) {
}
