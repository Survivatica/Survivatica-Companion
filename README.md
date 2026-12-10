# Survivatica Companion

Mod Fabric (Minecraft **1.21 à 1.21.11**, solo et serveur) qui accompagne [Survivatica](https://github.com/Survivatica/Survivatica) en survie.

- **Liste de farm** : le contenu d'une zone de stockage (shulkers comprises) compte comme « disponible » dans la Material List de Litematica.
- **Répartition** : les blocs farmés sont répartis instantanément dans des shulkers, par sous-région du schematic.

Le besoin et les choix techniques sont dans [CADRAGE.md](CADRAGE.md), et le workflow git dans [CONTRIBUTING.md](CONTRIBUTING.md).

## Versions et dépendances

Il y a un jar par version de Minecraft, sur la page [Releases](https://github.com/Survivatica/Survivatica-Companion/releases) : 1.21–1.21.1, 1.21.2–1.21.3, 1.21.4, 1.21.5, 1.21.6–1.21.8, 1.21.9–1.21.10 et 1.21.11. Les versions minimales sont indiquées dans les notes de release.

| Où | À installer |
|---|---|
| **Client** (solo ou multijoueur) | le mod, **Fabric API**, **MaLiLib**, **Litematica** |
| **Serveur** (multijoueur) | le **même jar** du mod et **Fabric API**. Ni MaLiLib ni Litematica. |

### Sur un serveur

On met le jar dans `mods/` du serveur, et chaque joueur l'a aussi côté client. C'est le serveur qui garde les zones, qui compte les zones de stockage et qui fait la répartition, comme le serveur intégré en solo. Sur un serveur sans le mod, le mod client l'indique et les zones et la répartition sont désactivées.

- **Zones par joueur** : chaque joueur a ses propres zones, enregistrées dans `<monde>/survivatica/players/<uuid>.json`. Les joueurs ne se marchent donc pas dessus.
- **Protections** :
  - une zone doit être dans la dimension du joueur et à moins de `maxDistance` blocs de lui, quand il la définit et quand il lance une répartition ;
  - un niveau de permission peut être exigé ;
  - la taille des zones et des demandes est limitée.
- **Limite** : les mods de protection de terrain (claims) ne sont pas consultés. Sur un serveur public, mettre `requiredPermissionLevel` à 2 réserve le mod aux opérateurs.
- **Configuration** : le fichier `config/survivatica-server.json` du serveur est créé au premier démarrage.

| Option | Défaut | Rôle |
|---|---|---|
| `requiredPermissionLevel` | 0 | Niveau de permission pour définir des zones et répartir (0 = tout le monde, 2 = opérateurs) |
| `maxDistance` | 512 | Distance max (blocs) entre le joueur et ses zones |
| `storageScanInterval` | 20 | Ticks entre deux lectures des zones de stockage (20 = 1 s) |
| `maxForceLoadedChunks` | 64 | Au-delà, les chunks déchargés d'un stockage ne sont pas lus depuis la sauvegarde |
| `maxBoxesPerZone` | 64 | Nombre max de boîtes par zone |
| `debugLogging` | false | Journal détaillé des scans |

## Développement

Il faut un JDK 21. La version de Minecraft se choisit avec `-Pmc=…` (un fichier par version dans `versions/`, 1.21.11 par défaut) :

```bash
./gradlew build                 # jar dans build/libs/ + tests unitaires
./gradlew build -Pmc=1.21.8     # même chose pour une autre version
./gradlew runClient             # client de dev avec MaLiLib et Litematica chargés
```

Tests en jeu (Fabric client gametest, à partir de 1.21.4) : ils créent un monde, utilisent les sélections et placements Litematica, puis vérifient le résultat. Sous Linux, on les lance dans un écran virtuel, sans fenêtre visible (paquet `xvfb`) :

```bash
xvfb-run -a ./gradlew runClientGameTest
```

Le test de performance (`PerfClientGameTest`) répartit un build d'**1 000 000 de blocs** (100 régions, environ 15 600 stacks) par le vrai chemin client → réseau → serveur, et inscrit les durées dans le journal. `ServerClientGameTest` connecte le client à un **vrai serveur dédié**.

Le test de démarrage serveur lance un vrai serveur Fabric avec seulement Fabric API et le jar, pour vérifier que le mod tourne sans MaLiLib ni Litematica :

```bash
scripts/server-smoke.sh 1.21.11 "$(ls build/libs/*+mc1.21.11.jar | grep -v sources)"
```

**Ajouter une version de Minecraft** : copier un fichier de `versions/` et y mettre les versions de Fabric API, MaLiLib, Litematica et Mod Menu correspondantes, ainsi que le dossier `compat` qui correspond (`src/compat/`). La CI et la release la prennent en compte toutes seules.

## Utilisation

Les zones se définissent avec la **sélection d'aire de Litematica**. Toutes les boîtes de la sélection courante sont prises, et une zone peut donc couvrir plusieurs pièces. Les zones sont enregistrées par le serveur (le serveur intégré en solo), dans la sauvegarde du monde : `survivatica/players/<uuid>.json`. Un monde créé avec la 0.1 récupère automatiquement son ancien `survivatica/zones.json`.

| Raccourci | Action |
|---|---|
| `K + C` | Ouvrir les paramètres (tous les raccourcis s'y changent) |
| `K + R` | Afficher / masquer les zones dans le monde |
| `K + S` | Sélection courante → **zone de stockage** |
| `K + I` | Sélection courante → **zone d'entrée** |
| `K + O` | Sélection courante → **sortie de la région courante**, puis passage à la région suivante non assignée |
| `K + →` / `K + ←` | Région suivante / précédente, pour en réassigner une |
| *(non défini par défaut)* | Effacer la sortie de la région courante |
| `K + Z` | **Écran des zones** : stockage, entrée, sortie de chaque région |
| `K + P` | **Écran de répartition** avec un aperçu (rien n'est déplacé) |
| `K + D` | **Lancer** la répartition affichée par l'aperçu |
| `K + U` | **Annuler** la dernière répartition |

### Écrans et messages

- **Écran des zones** (`K + Z`) :
  - une carte pour le stockage, avec le nombre d'items comptés, et une pour l'entrée ;
  - une barre « sorties assignées » ;
  - la liste des sous-régions, chacune avec les boutons **Cibler** (en faire la région que `K + O` assignera) et **Effacer** (retirer sa sortie).
- **Messages** : ils s'affichent sur **une seule ligne au-dessus de la barre d'outils**, chaque nouveau message remplaçant le précédent. Ils ne s'empilent plus.

### Affichage des zones

Les zones sont dessinées dans le monde :
- **Couleurs** : vert pour le stockage, bleu pour l'entrée, orange pour les sorties, jaune pour la **région courante** (celle que `K + O` assignera), rouge pour une sortie que le dernier aperçu (`K + P`) a jugée **trop petite**.
- **Noms** : chacune porte son nom au-dessus (Stockage, Entrée, `Region_03`…).
- **Réglages** : `K + R` masque ou réaffiche tout. Les couleurs, l'épaisseur des lignes, la taille des noms, la distance d'affichage et ce qui est dessiné se règlent dans les paramètres.

### Paramètres

Les paramètres ont quatre onglets : **Général**, **Affichage**, **Couleurs** et **Raccourcis**. On y accède de trois façons :
- `K + C` ;
- **Mod Menu**, avec le bouton « Configurer », si Mod Menu est installé ;
- depuis **les options de Litematica** : le menu déroulant en haut à droite de tout écran de configuration MaLiLib permet de passer à *Survivatica Companion*.

### Liste de farm (zone de stockage)

Une fois la zone de stockage définie (`K + S`), son contenu est relu **toutes les secondes** et s'ajoute à la colonne « disponible » de la Material List de Litematica : **disponible = inventaire + zone**. Le HUD de Litematica se met à jour tout seul (toutes les 2 s), et « Hide available » masque ce qui est farmé. L'option *Compter la zone de stockage* (config, `K + C`) active ou coupe ce comptage.

- Ce qui est compté : les coffres (y compris piégés et en cuivre), les barils et les shulkers posées. Le contenu des **shulkers rangées dans ces conteneurs** est compté aussi, avec le même calcul que Litematica.
- Un double coffre compte une seule fois.
- Un coffre situé dans un chunk déchargé garde son dernier contenu connu. Au premier passage de la session, le chunk est relu depuis la sauvegarde, dans la limite de 64 chunks par zone.

### Répartition par sous-région

1. Mets dans la **zone d'entrée** (coffres ou barils) tous les blocs, en vrac ou en shulkers, **plus des shulkers vides** : il en faut une par tranche de 27 stacks et par région.
2. Assigne une **sortie** (coffres ou barils) à chaque sous-région (`K + O`).
3. `K + P` ouvre l'**écran de répartition**. En haut, il affiche des totaux : régions, shulkers utilisées sur celles disponibles, items manquants, surplus. Dessous, chaque région a une carte : une couleur (vert = complète, orange = il manque des items, rouge = pas de sortie ou sortie trop petite), une barre de progression, ses shulkers et les icônes des items qui manquent (le survol montre le nom et la quantité). Les items jamais répartis (renommés, abîmés…) apparaissent en bas.
4. Le bouton **Répartir** (ou `K + D`), dans les 2 minutes et si rien n'a changé entre-temps, exécute la répartition **instantanément**.
5. **Annuler** : le bouton **Annuler** (ou `K + U`) remet les coffres d'entrée et de sortie exactement comme avant la dernière répartition. Le serveur garde une copie de leur contenu juste avant l'écriture.
   - **Annulation refusée** si un de ces coffres a changé depuis, par exemple une shulker prise. Rien n'est alors modifié : sinon des items seraient créés ou perdus.
   - **Une seule annulation**, celle de la dernière répartition.
   - **Durée de conservation** : la copie est gardée tant que le serveur tourne, même si on se déconnecte. Elle est perdue au redémarrage du serveur ou du monde solo.

Les règles appliquées :
- **Demande** : pour chaque sous-région, c'est la Material List de Litematica de cette région.
- **Pénurie** : les régions sont servies dans l'ordre de construction. Pour chaque item, la première région qui en manque reçoit ce qui reste, et les suivantes n'en reçoivent pas.
- **Emballage** : les shulkers de l'entrée sont vidées et réutilisées. Chaque shulker de sortie reçoit 27 stacks mélangés, sans tri, et va dans une place libre d'un coffre de sortie. Ce qui est déjà dans un coffre de sortie n'est pas touché.
- **Surplus** : il retourne dans l'entrée, rangé dans les shulkers restantes, ou en vrac s'il n'y en a plus.
- **Items non répartis** : les items renommés ou modifiés (outils, bundles…) ne sont jamais répartis. Ils restent dans l'entrée.
- **Sécurité** : tout est lu puis recalculé en mémoire, et le mod vérifie qu'aucun item n'est créé ni perdu avant d'écrire, en une seule fois. Les zones d'entrée et de sortie doivent être chargées : reste à proximité. Fais une sauvegarde du monde avant la première fois.

Les régions sont les sous-régions du **placement Litematica sélectionné**, prises dans l'ordre de construction : `Region_01`, `Region_02`…, avec un tri naturel des numéros.
