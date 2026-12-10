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
./gradlew build        # jar dans build/libs/
./gradlew runClient    # client de dev avec MaLiLib et Litematica chargés
```

En jeu, le raccourci par défaut `K + C` ouvre la configuration.
