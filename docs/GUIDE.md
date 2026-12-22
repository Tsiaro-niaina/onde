# Jouer avec Onde

[Retour au projet](../README.md)

## Téléphone horizontal

Placez le téléphone en paysage, caméra frontale à gauche ou à droite. Les rôles correspondent aux côtés de l’écran en miroir. Le haut commande toujours davantage de volume avec la main d’expression. Pour passer en mineur, penchez la main d’accord vers le bord extérieur du même côté. Les articulations gardent les proportions de la caméra, y compris sur un écran ultralarge.

Si vous retournez le téléphone de 180°, laissez l’interface se redresser. L’accord est relâché au changement d’orientation et reprend dès qu’une nouvelle paire valide est détectée. Un léger mouvement du téléphone qui ne fait pas pivoter l’écran ne déclenche pas ce recalage.

## Cadrer les deux mains

Quand une main manque, le rectangle central indique le champ de la caméra. Reculez légèrement ou rapprochez les paumes, en laissant un espace entre elles et en gardant les poignets dans le cadre. Le cadre reste visible si les mesures sont activées. Le message précise le rôle de la main manquante, estimé à partir de la position de l’autre main.

**Réglages → Détection** affiche le mode actif. Un appui passe de sensible à standard ou inversement et relance la caméra. La détection sensible est activée par défaut. Si Onde répond à une main absente, revenez au mode standard. Pour comparer, conservez les mêmes gestes, le même profil et le même éclairage.

## Jouer La majeur puis La mineur

Au lancement la tonalité est La (A). En mode droitier, placez la main gauche du côté gauche de l’écran et la droite du côté droit, paumes vers la caméra. Gardez les deux index levés, pouces repliés. Chaque doigt compté a une pointe blanche. Lisez **ACCORD · I** à gauche et **EXPRESSION · 1 · base** à droite. L’accord central indique le son effectivement commandé après stabilisation.

1. Orientez la paume gauche vers le centre en gardant les doigts vers le haut. Le mode doit afficher MAJEUR et l’accord La.
2. Sans déplacer le poignet gauche, penchez la main entière vers le bord gauche. La base du majeur et celle de l’annulaire doivent passer à gauche du poignet dans la vue miroir. Attendez MINEUR et Lam.
3. Revenez vers le centre sans changer les doigts. Le mode gaucher inverse les côtés. Si le degré change, vérifiez les pointes blanches, notamment le pouce. Si l’un des deux libellés affiche un tiret, recadrez la main. Évitez de croiser les bras.

À gauche, si le pouce est ouvert avec l’index, le degré devient II. Gardez seulement l’index à gauche et levez l’index et le majeur à droite pour obtenir **La inv.** puis **Lam inv.** en inclinant la paume gauche. La note la plus grave devient Do♯ puis Do. Le pouce droit règle l’octave.

Le début du tutoriel permet de s’exercer à cette alternance dans la tonalité choisie. La transposition verticale est désactivée par défaut. Réglages → Transposition permet de choisir le haut, le bas ou les deux zones.

## Gestes et enregistrement

| Geste | Effet |
|---|---|
| Gauche, 1 à 5 doigts dont le pouce | I à V |
| Index et auriculaire seuls, puis avec le pouce | VI puis VII |
| Incliner la main d’accord vers l’extérieur | Mineur, revenir vers le centre pour majeur |
| Toute la main d’accord dans la moitié haute ou un point dans les 20 % inférieurs | +1 ou −1 demi-ton si la zone est activée |
| Droite, 1 ou 2 doigts hors pouce | Accord ouvert ou premier renversement |
| 3 ou 4 doigts hors pouce | maj7 ou 7 en majeur, m7 ou dim7 en mineur |
| Pouce droit écarté | −1 octave |
| Lever ou incliner la droite | Volume ou ouverture du filtre |
| Fermer une main | Relâchement du son |

Choisir la tonalité parmi les douze notes, puis Warm Synth, Bright Synth, Retro Synth, Strings ou Horns. Le bouton WAV enregistre le flux mono 16 bits à la fréquence de sortie. Arrêter avant de quitter. Les enregistrements sont privés à l’application et supprimés à la désinstallation. Pour les récupérer sur un appareil autorisant cet accès, utiliser `adb pull /sdcard/Android/data/fr.onde/files/Music`. La taille maximale est d’environ 2 Go par prise.

## Optimiser sur un téléphone modeste

Commencer en profil équilibré. Si Android signale une chauffe modérée ou le mode économie d’énergie, le profil effectif devient économique. Le choix de l’utilisateur, le mode gaucher et le moteur validé sont conservés après relance. En l’absence de mains, le dessin et le traitement ralentissent, puis le son se met en veille hors enregistrement.

Dans **Réglages → Comparer CPU et GPU**, présenter deux paumes à bonne distance. L’application réutilise une image en mémoire pendant quelques secondes sans l’enregistrer. Elle conserve le GPU uniquement si les deux mains restent reconnues sur les passages mesurés et que la médiane baisse d’au moins 15 %. **Revenir au CPU** reste disponible si la mémoire, la batterie ou la qualité du suivi se dégradent. Un test sur image fixe ne prédit pas tous les coûts pendant le jeu.

Pour recueillir les mesures d’une installation existante sur Fedora avec adb et Python 3, exécuter depuis la racine du projet.

```bash
scripts/diagnostic.sh 120 equilibre
# Suivi en direct pendant une autre séance
adb logcat -T 1 -v time -s OndeStats:I | python3 scripts/stats.py --direct
```

Le suivi direct affiche une ligne par seconde. « Même côté » compte les images où les deux mains ont reçu la même étiquette gauche ou droite. « I de base maj/min » compte les images de La et Lam si la tonalité est La et la transposition désactivée. Pour arrêter le suivi, utiliser Ctrl+C. Pour relire une séance, utiliser `python3 scripts/stats.py < fichier.log`.

Les relevés sous build/mesures incluent un résumé par moteur, résolution, orientation et nombre de mains. Les lignes OndeStats ne contiennent ni images ni coordonnées. Examiner les autres journaux système avant de les partager.
