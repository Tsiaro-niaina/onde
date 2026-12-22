# Crédits d’Onde

## Projet original

**[Gesture Synth](https://github.com/ericwei97-cloud/gesture-synth) — © 2026 Eric Wei**

Onde est une adaptation Android indépendante du [synthétiseur gestuel en ligne](https://gesture-synth-weld.vercel.app/). Le jeu à deux mains, les degrés, les renversements et les gestes d’expression s’inspirent de ce travail. L’interface Android, le moteur Rust et les études Marée et Reflets ont été réalisés pour Onde.

La [licence originale](LICENSE-Gesture-Synth) est reproduite à l’identique dans ce dépôt et dans les ressources de l’application. Voir la [révision de référence](https://github.com/ericwei97-cloud/gesture-synth/blob/7ee25ba8c30f0a0cf544835a2dae199e4b7b9484/LICENSE). Eric Wei autorise les adaptations et le partage avec attribution pour un usage personnel, éducatif et non commercial. Pour une utilisation commerciale de son travail, il faut son autorisation.

## Adaptation Android

[Tsiaro-niaina](https://github.com/Tsiaro-niaina) développe Onde pour jouer sur téléphone en mode paysage. Le traitement des gestes et la synthèse s’exécutent localement. Le projet ne distribue ni le JavaScript ni les morceaux du site original.

## Suivi des mains

[MediaPipe Hand Landmarker](https://ai.google.dev/edge/mediapipe/solutions/vision/hand_landmarker/android) de Google fournit le suivi des 21 repères de chaque main. Onde utilise Tasks Vision 0.10.21 et le [modèle Hand Landmarker float16 v1](https://storage.googleapis.com/mediapipe-models/hand_landmarker/hand_landmarker/float16/1/hand_landmarker.task), embarqué dans `app/src/main/assets/hands.task`.

- [Code et licence de MediaPipe](https://github.com/google-ai-edge/mediapipe)
- [Texte de la licence Apache 2.0 embarqué](app/src/main/assets/Apache-2.0.txt)
- [Dépendances Android et versions](scripts/deps.sh) et [empreintes de vérification](scripts/checksums)

Les composants tiers conservent leurs licences respectives.
