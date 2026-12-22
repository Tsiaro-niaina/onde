<h1><img src="app/src/main/res/drawable-nodpi/onde.png" width="54" height="54" align="absmiddle" alt=""> Onde</h1>

**Un synthétiseur Android qui se joue à deux mains, devant la caméra frontale.** La main gauche choisit l’accord. La droite contrôle le renversement, le volume et le filtre. Inclinez la paume gauche pour passer du majeur au mineur.

**[Télécharger Onde pour Android (.apk)](https://github.com/Tsiaro-niaina/onde/releases/latest/download/Onde.apk)** · [Notes de version](https://github.com/Tsiaro-niaina/onde/releases/latest) · [SHA-256](https://github.com/Tsiaro-niaina/onde/releases/latest/download/Onde.apk.sha256)

Sur un téléphone **Android 9 ou plus récent, ARM64**, ouvrez le fichier téléchargé et suivez les indications d’Android. L’APK de test est signé avec la clé de développement d’Onde.

![Écran de jeu d’Onde en paysage, avec le cadre de détection au centre et les commandes de tonalité, de timbre et d’enregistrement en bas](docs/images/onde-accueil.png)

*Onde 0.4.0 sur Android, en attente des deux mains.*

<details>
<summary>Voir la grille des douze tonalités</summary>

![Douze tonalités, avec la note active en vert menthe](docs/images/onde-tonalite.png)

</details>

Onde est une adaptation native de [Gesture Synth](https://github.com/ericwei97-cloud/gesture-synth), créé par **Eric Wei**. Le moteur musical est écrit en Rust. Android gère la caméra, l’interface et la sortie audio. Le suivi MediaPipe s’exécute sur le téléphone, sans accès Internet ni microphone.

[Guide de jeu](docs/GUIDE.md) · [Architecture](ARCHITECTURE.md) · [Mesures sur Android](MESURES.md) · [Crédits et licence](CREDITS.md)

## Jouer son premier accord

Posez le téléphone en paysage, face à vous, et autorisez l’accès à la caméra. Gardez les deux poignets dans le cadre. Les pointes blanches indiquent les doigts que l’application compte.

Avec la tonalité **La** et le mode droitier par défaut, essayez ces trois gestes.

| Accord | Main gauche | Main droite |
|---|---|---|
| La | Index seul, paume légèrement inclinée vers le centre | Index seul |
| La mineur | Index seul, paume inclinée vers le bord gauche, poignet fixe | Index seul |
| La en premier renversement | Même geste que pour La | Index et majeur |

À gauche, le pouce ouvert compte comme un doigt. À droite, il fait descendre l’accord d’une octave. Le mode gaucher échange les rôles.

Dans **Apprendre**, le tutoriel interactif et deux études, *Marée* et *Reflets*, permettent de travailler les transitions. Cinq timbres sont disponibles. Le bouton **WAV** enregistre le son de l’instrument.

## Compiler depuis les sources

Le projet cible **Android 9 ou plus récent**, sur ARM64 avec caméra frontale. La compatibilité avec les appareils à pages mémoire de 16 Kio reste à vérifier.

Sur Fedora, installez Rust stable avec rustup, un JDK 17 complet et les outils en ligne de commande du SDK Android. Placez `sdkmanager` dans le `PATH`. La compilation utilise directement Cargo, javac et les outils Android.

```bash
sudo dnf install git gcc curl zip unzip java-17-openjdk-devel android-tools python3
git clone https://github.com/Tsiaro-niaina/onde.git
cd onde
export ANDROID_HOME="$HOME/Android/Sdk"
sdkmanager --sdk_root="$ANDROID_HOME" "platforms;android-35" "build-tools;35.0.0"
rustup target add aarch64-linux-android
scripts/test.sh
scripts/build.sh
```

Adaptez `ANDROID_HOME` à votre installation. Si Fedora ne propose pas le paquet JDK 17, utilisez un JDK autonome et placez son répertoire `bin` en tête du `PATH`. La première compilation télécharge les dépendances et vérifie leurs empreintes. Le modèle de détection est inclus dans le dépôt.

Le script produit `Onde.apk` et `Onde.apk.sha256` à la racine. Avec le débogage USB activé et l’ordinateur autorisé sur le téléphone, exécutez ensuite ces commandes.

```bash
sha256sum -c Onde.apk.sha256
adb install --no-incremental -r Onde.apk
adb shell am start -n fr.onde/.Main
```

La clé de développement `debug.jks` est créée localement. Conservez-la pour mettre à jour vos propres installations. Elle est exclue du dépôt.

## Performances et limites

Commencez avec le profil **Équilibré**. **Réglages → Test CPU / GPU** permet de choisir le moteur adapté au téléphone. Si Android signale une chauffe modérée, Onde réduit la cadence de traitement.

Sur un Samsung SM-G988U1 en profil économique, la version 0.3.4 a analysé environ 15 images par seconde pendant les séquences où les deux mains restaient visibles. Ce chiffre mesure la cadence du suivi. La précision des accords, les pertes de mains et la latence jusqu’au haut-parleur nécessitent des mesures distinctes.

Pour exécuter le banc d’essai Rust sur ordinateur, utilisez `cargo run --release --example bench`. Le [rapport de mesures](MESURES.md) explique comment reproduire les essais Android.

## Crédits

Merci à **Eric Wei**, auteur de [Gesture Synth](https://gesture-synth-weld.vercel.app/), pour le projet original. Sa [licence](LICENSE-Gesture-Synth) autorise le partage des adaptations avec attribution à des fins personnelles, éducatives et non commerciales. Toute utilisation commerciale de son travail nécessite son autorisation.

Adaptation Android par [Tsiaro-niaina](https://github.com/Tsiaro-niaina). Le suivi des mains utilise [MediaPipe Hand Landmarker](https://ai.google.dev/edge/mediapipe/solutions/vision/hand_landmarker/android) de Google. Les [crédits détaillés](CREDITS.md) recensent les références et les composants tiers.
