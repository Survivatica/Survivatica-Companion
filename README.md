# Survivatica Companion

Mod Fabric (client, Minecraft **1.21.11**) qui accompagne [Survivatica](https://github.com/Survivatica/Survivatica) en survie.

- **Liste de farm** : le contenu d'une zone de stockage (shulkers comprises) compte comme « disponible » dans la Material List de Litematica.
- **Répartition** : les blocs farmés sont répartis instantanément dans des shulkers, par sous-région du schematic.

Le besoin et les choix techniques sont dans [CADRAGE.md](CADRAGE.md), et le workflow git dans [CONTRIBUTING.md](CONTRIBUTING.md).

## Dépendances

Il faut que ces mods soient installés :

| Mod | Version |
|---|---|
| Fabric Loader | 0.20.1 ou plus récent |
| Fabric API | 0.141.7+1.21.11 |
| MaLiLib | 0.27.21 |
| Litematica | 0.26.17 |

MaLiLib et Litematica sont les builds de sakura-ryoko.

## Développement

Il faut un JDK 21.

```bash
./gradlew build        # jar dans build/libs/ + tests unitaires
./gradlew runClient    # client de dev avec MaLiLib et Litematica chargés
```

Tests en jeu (Fabric client gametest) : ils créent un monde, utilisent les sélections et placements Litematica, puis vérifient le résultat. Sous Linux, on les lance dans un écran virtuel, sans fenêtre visible (paquet `xvfb`) :

```bash
xvfb-run -a ./gradlew runClientGameTest
```

## Utilisation (solo)

Les zones se définissent avec la **sélection d'aire de Litematica**. Toutes les boîtes de la sélection courante sont prises, et une zone peut donc couvrir plusieurs pièces. Les zones sont enregistrées dans la sauvegarde du monde, dans `survivatica/zones.json`.

| Raccourci | Action |
|---|---|
| `K + C` | Ouvrir la configuration (tous les raccourcis s'y changent) |
| `K + S` | Sélection courante → **zone de stockage** |
| `K + I` | Sélection courante → **zone d'entrée** |
| `K + O` | Sélection courante → **sortie de la région courante**, puis passage à la région suivante non assignée |
| `K + →` / `K + ←` | Région suivante / précédente, pour en réassigner une |
| *(non défini par défaut)* | Effacer la sortie de la région courante |
| `K + Z` | Résumé des zones |

Les régions sont les sous-régions du **placement Litematica sélectionné**, prises dans l'ordre de construction : `Region_01`, `Region_02`…, avec un tri naturel des numéros.
