# Mesures sur Android

## Premiers essais sur Samsung SM-G988U1

Le téléphone était en état thermique modéré (2) lors des relevés. Le profil économique sélectionné automatiquement utilisait 320 × 240. Ces résultats portent sur un seul appareil. Ils ne permettent pas de prévoir la consommation ni les performances de tous les Android modestes.

### Inférence à deux mains

La comparaison intégrée dans la 0.2.0 a donné 85,959 ms sur CPU et 38,444 ms sur GPU en médiane sur la même image. Les deux moteurs ont reconnu les deux mains sur les onze passages mesurés. Le GPU a donc été retenu localement. Les mesures en jeu ci-dessous portent sur des gestes différents à des moments différents. Elles incluent également les changements d’architecture.

| Fenêtres comportant exclusivement deux mains | 0.1.2 CPU | 0.2.0 GPU |
|---|---:|---:|
| Fenêtres d’environ une seconde | 33 | 17 |
| Images analysées | 286 | 258 |
| Cadence moyenne par fenêtre | 7,9 i/s | 14,9 i/s |
| Durée moyenne d’inférence par fenêtre | 89,4 ms | 49,2 ms |
| Réception image → DSP, moyenne des derniers relevés | 92,4 ms | 52,5 ms |
| File PCM estimée | 12 ms | 16 ms |

La cadence augmente de 89 % et le délai interne moyen baisse de 43 %. La conversion de l’image vers RGBA et la préparation du conteneur prennent en moyenne 1,47 ms sur GPU côté application. La résolution du compteur est d'une milliseconde pour l’inférence. Les moyennes sont calculées sur les fenêtres, sans pondération. Le nombre de mains est celui que renvoie le modèle. Sans vérité terrain, il ne donne pas un taux de reconnaissance. Trois transitions de deux mains vers moins de deux mains apparaissent dans les fenêtres mixtes du relevé GPU. Aucun doublon d’étiquette dans ce relevé.

La file audio s'ajoute au délai interne. Les deux valeurs excluent une partie de la chaîne physique. La cible de 20 à 30 analyses par seconde n’est pas atteinte sur ce profil, qui vise environ 15 pour contenir la chauffe. Le test ne valide pas une latence acoustique inférieure à 20 ms.

### Audio et mémoire

Le compteur cumulatif de sous-alimentation a atteint 2 sur le premier relevé CPU et au moins 4 dans le processus de calibration GPU 0.2.0, y compris pendant des silences. La 0.2.1 précharge le flux et suspend le thread au repos. Les 97 premières fenêtres après démarrage normal GPU sur 0.2.1 comprennent 94 fenêtres sans main et 3 mixtes, avec 17 images à une main. Le thread s'est réveillé, la file a atteint 12 ms puis est revenue à zéro. Aucune sous-alimentation observée sur cette séquence. Aucun accord à deux mains n'a été observé pendant cette dernière mesure. La validation du son sous charge reste donc ouverte.

La mémoire PSS relevée par Android est passée de 180 470 Kio sur la référence CPU à 244 933 Kio après calibration CPU/GPU, puis à 228 796 Kio après un démarrage GPU normal. Les durées d’observation et l’activité diffèrent. Cette hausse compte sur un appareil limité en RAM. Le CPU reste le choix initial. En cas de mémoire basse à l’ouverture, la délégation GPU est désactivée pour la session.

Le journal natif MediaPipe a signalé une écriture multiple sur un tenseur au premier lancement GPU, également lors du démarrage sans calibration. Aucun plantage observé pendant ces essais. Le problème de synchronisation potentiel reste à investiguer. Utiliser **Réglages → Revenir au CPU** en cas d’instabilité.

## Suivi des accords en paysage

Les relevés des versions suivantes ont été effectués à 960 × 720 sur le même téléphone avec le GPU. Chaque ligne regroupe des fenêtres d’environ une seconde pendant lesquelles le modèle a détecté deux mains sur toutes les images. Les gestes et la température variaient entre les séances. La comparaison ne mesure donc pas le gain attribuable à chaque version.

| Version | Images | Analyses/s | Observations |
|---|---:|---:|---|
| 0.3.2 | 846 | 16,9 | Les étiquettes de côté étaient identiques sur 269 images. Les poignets permettent alors d’attribuer les rôles. |
| 0.3.3 | 109 | 15,0 | Les 109 accords sont en position fondamentale. Les doigts comptés à gauche passent de l’index avec pouce à l’index seul. |
| 0.3.4 | 409 | 15,0 | 273 commandes majeures et 136 mineures. Le profil économique était actif en raison de la chauffe. |

### La majeur et La mineur

Lors d’un autre passage de six secondes en 0.3.3, la main d’expression a conservé la position fondamentale. Les deux changements de degré coïncident avec les fenêtres où le pouce de la main d’accord a été compté en plus de l’index.

| Séquence | Index seul | Index avec pouce | Images en mineur | Dont degré I en mineur | Changements de degré |
|---|---:|---:|---:|---:|---:|
| Début | 31 | 0 | 0 | 0 | 0 |
| Première inclinaison | 15 | 17 | 22 | 6 | 2 |
| Deuxième inclinaison | 31 | 0 | 27 | 27 | 0 |

La version 0.3.4 ajoute un contrôle horizontal de la pointe du pouce. Le [test de régression](tests/gestures.rs) couvre une main simulée inclinée à 35°. Le dernier essai sur appareil ne contenait aucune commande du degré I en position fondamentale. Le contrôle n’a rejeté aucun pouce durant cette séance. Le bénéfice pour La mineur reste à vérifier sur des gestes annotés.

### Limites

Aucune sous-alimentation audio n’a été signalée durant les 409 images de la dernière série. Trois pertes de la paire ont été observées dans les fenêtres mixtes. Le relevé ne distingue pas un retrait volontaire de la main d’un défaut du suivi. Seule l’orientation à 90° a été observée pendant ces essais sur téléphone. Les deux orientations paysage sont couvertes par les tests de rotation sur mire.

## Reproduire les mesures

Depuis la racine du dépôt, sur un appareil avec Onde installé et le débogage USB autorisé, lancer les commandes suivantes.

```bash
scripts/diagnostic.sh 120 equilibre
adb logcat -T 1 -v time -s OndeStats:I | python3 scripts/stats.py --direct
```

Les relevés restent sous `build/mesures/`. Le compteur `underruns` est cumulatif pendant la durée de vie de la sortie audio. Comparer ses valeurs en début et fin de séance. Le délai nul en veille indique une absence de traitement audio. Le [protocole de mesure](ARCHITECTURE.md) décrit les limites et le test de latence physique.
