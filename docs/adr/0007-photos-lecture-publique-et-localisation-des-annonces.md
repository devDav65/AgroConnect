# ADR 0007 — Annonces : photos, lecture publique et localisation

- **Statut** : accepté
- **Date** : 2026-12-03
- **Contexte du lot** : phase 3, lot 6 (modules `storage` et `marketplace`)

## Contexte

Le lot 6 permet aux producteurs de publier des annonces avec photos, et aux acheteurs de les chercher. Trois questions ne sont pas tranchées par CLAUDE.md :

1. **Photos** : CLAUDE.md §5 impose l'envoi par URL pré-signée, un type réel et une taille vérifiés côté serveur, et §4.5 la suppression de l'EXIF (dont le GPS) avant envoi. L'application mobile peut le faire, mais pas un navigateur sans code supplémentaire.
2. **Lecture** : les annonces doivent-elles être visibles sans compte ?
3. **Localisation** : la position GPS d'une exploitation est une donnée sensible (sécurité du producteur et de sa récolte).

## Décision (validée le 2026-12-03)

**Photos (option A)**

- Le client demande une URL pré-signée (`PUT`, 5 min) pour un média `PENDING`, envoie le fichier directement au stockage S3, puis demande la confirmation.
- À la confirmation, le serveur lit l'objet, vérifie le **type réel** par ses octets de signature (JPEG ou PNG uniquement) et la taille (8 Mo au plus), puis **réencode** l'image : affichage (1280 px au plus) et miniature (320 px au plus), en JPEG. Le réencodage supprime toujours l'EXIF, quel que soit le client. L'original est supprimé.
- Le bucket reste privé ; la lecture se fait par URL signée de courte durée (15 min).
- Les médias `PENDING` jamais confirmés sont purgés.

**Lecture publique (option A)**

- La recherche et la fiche d'une annonce **publiée** sont accessibles sans compte, avec limitation de débit. Le numéro du vendeur n'est jamais exposé : le contact passe par les demandes d'achat (lot 7) et la messagerie (lot 9). Seuls le nom affiché et la région du vendeur apparaissent.

**Localisation (option A)**

- Le point GPS exact (facultatif) est stocké mais **jamais renvoyé** par l'API. Le public voit la région, un lieu en texte libre saisi par le vendeur (village, marché) et, si l'acheteur fournit sa position, une **distance arrondie au kilomètre**.

**Publication** : rôle `PRODUCER` uniquement pour l'instant (permission `listing:create`).

**Dev** : `S3_PUBLIC_ENDPOINT` donne l'URL du stockage vue par les clients (un téléphone sur le Wi-Fi ne voit pas `localhost`) ; l'exposition de SeaweedFS sur le réseau local est une option de dev.

## Conséquences

- Coût CPU du réencodage à chaque photo : acceptable au volume du MVP ; à revoir (file de traitement) si le volume l'exige.
- Formats acceptés limités à JPEG et PNG (l'application mobile envoie du JPEG ; le web convertira avant envoi).
- La distance arrondie limite, sans l'empêcher totalement, une triangulation par requêtes répétées : la limitation de débit et l'arrondi au kilomètre la rendent coûteuse et imprécise.
