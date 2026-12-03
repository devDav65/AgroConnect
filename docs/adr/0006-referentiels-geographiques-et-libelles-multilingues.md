# ADR 0006 — Référentiels : découpage géographique et libellés multilingues

- **Statut** : accepté
- **Date** : 2026-12-03
- **Contexte du lot** : phase 3, lot 5 (module `catalog`)

## Contexte

Le lot 5 crée les référentiels utilisés par les annonces (lot 6) : catégories, produits, unités et découpage géographique. Deux questions ne sont pas tranchées par CLAUDE.md :

1. **Préfectures et localités** : CLAUDE.md §9 interdit de les inventer ; elles doivent venir d'une source officielle, pas encore fournie. Seules les 5 régions sont connues.
2. **Libellés** : les catégories, produits et unités sont modifiables par l'admin, donc leurs noms ne peuvent pas vivre dans les fichiers i18n des clients. L'interface doit être prête pour l'éwé (`ee`) et le kabiyè (`kbp`) sans traduction inventée.

## Options

**Découpage géographique**

- **A** : seules les 5 régions maintenant ; la table des localités est créée au moment de l'import de la source officielle. La localité d'une annonce reste facultative d'ici là.
- **B** : tables `prefectures` et `localities` créées vides, remplies à la main par l'admin. Risque de données non officielles, incohérentes, à nettoyer lors de l'import.

**Libellés**

- **A** : colonnes `name_fr` (obligatoire), `name_ee` et `name_kbp` (facultatives) ; repli sur le français.
- **B** : table de traductions générique (entité, champ, langue, texte). Plus souple, mais jointures et code supplémentaires sans besoin actuel.

## Décision

Option **A** pour les deux (validée le 2026-12-03).

- `regions` : 5 lignes insérées par migration, clé = code stable (`MARITIME`, `PLATEAUX`, `CENTRALE`, `KARA`, `SAVANES`), lecture seule dans le back-office. Aucune préfecture ni localité : `TODO(verify)` jusqu'à la source officielle.
- `categories`, `products`, `units` (et `regions`) : `name_fr` obligatoire, `name_ee` et `name_kbp` facultatives. Les clients affichent la langue demandée si elle est renseignée, sinon le français.

## Conséquences

- Ajouter une langue demande une migration (colonne) : acceptable pour les 3 langues prévues.
- L'import des localités (lot ultérieur) ajoutera une table `localities` liée à `regions` et une colonne facultative sur les annonces ; les annonces déjà créées garderont seulement leur région et leur point GPS.
- La recherche de localité par nom (autocomplétion) n'est pas disponible avant cet import.
