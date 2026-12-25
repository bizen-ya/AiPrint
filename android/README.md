# AiPrint pour Android

Texte, listes à cocher, photos, PDF, QR codes, codes-barres et vignettes dessinées par IA, pour la Phomemo M02 Pro.
Android 9 ou plus récent. Internet ne sert qu'aux vignettes, avec le serveur choisi par l'utilisateur.

## Ajouter une imprimante

Tout se passe dans `app/src/main/java/org/bizen/aiprint/printer/` :

- **Même langage qu'un modèle existant** : ajouter une ligne dans `PrinterCatalog` (largeur en points, résolution, nom Bluetooth).
- **Autre langage** : écrire une classe qui implémente `PrinterDriver`, puis ajouter la ligne au catalogue.

L'écran, le rendu et le Bluetooth s'adaptent à la largeur et au langage du modèle.
Liaisons prises en charge : Bluetooth LE, et Bluetooth classique pour une imprimante déjà associée à l'appareil. Pour une autre, implémenter `PrinterLink`.

## Langues

Français, anglais, allemand, espagnol et italien. L'application suit la langue de l'appareil, en anglais si elle n'est pas traduite ; le menu ⋮ permet d'en choisir une autre.

- Textes de l'interface : `res/values/strings.xml` (anglais) et `res/values-fr`, `-de`, `-es`, `-it`
- Mode enfant : `assets/enfant.tsv`, une colonne par langue, le français de `Catalog.java` servant de clé
- Noms des icônes : `assets/icones/`, préparés par `tools/police.py`

Pour en ajouter une : ces trois endroits, puis `LocalizedActivity.LANGUAGES`. `LanguageTest` signale les textes manquants.

## Construire et tester

    sudo apt install aapt apksigner zipalign dalvik-exchange maven
    KEYSTORE=/chemin/hors/du/depot/aiprint.p12 KEYSTORE_PASS_FILE=/chemin/hors/du/depot/mot-de-passe.txt tools/build.sh
    tools/test.sh
    LANGUE=de tools/test.sh

La dernière commande joue les mêmes tests en allemand (`en`, `es` et `it` aussi) ; captures dans `build/shots-de`.

Pour chaque nouvelle version, augmenter `VERSION_CODE` dans `tools/build.sh` et signer avec la même clé,
sinon Android refuse la mise à jour.

## Sources du protocole

[s04/phomemo](https://github.com/s04/phomemo/blob/main/PROTOCOL.md),
[theacodes/phomemo_m02s](https://github.com/theacodes/phomemo_m02s),
[vivier/phomemo-tools](https://github.com/vivier/phomemo-tools).
Codes : [ZXing](https://github.com/zxing/zxing) (licence Apache 2.0).

Ne jamais envoyer `1F 11 NN` avec NN > 0x14 : cette commande a rendu une M02X inutilisable.
