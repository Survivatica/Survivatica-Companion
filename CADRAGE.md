# Survivatica Companion : cadrage du besoin et choix techno

> Statut : **besoin et techno validés** (§2, §5, §6). Prêt pour le squelette du mod. Aucune ligne de code.

## 1. Contexte

**Survivatica** (app desktop, Rust) prend un `.litematic`, le nettoie, le simplifie et le **découpe en sous-régions**. Chaque sous-région tient dans 64, 27 ou 1 shulker(s), et l'ordre des régions suit l'ordre de construction. L'export donne un seul `.litematic` avec N sous-régions, ou un fichier par région.

Deux étapes restent manuelles en jeu :

1. **Farmer** tous les blocs du build.
2. **Répartir** les blocs farmés par sous-région, puis construire.

Le « Companion » est la brique en jeu qui outille ces deux étapes.

## 2. Décisions prises

| | Décision |
|---|---|
| Où on joue | **Solo et serveur.** Au départ, solo seulement (serveur intégré). Depuis la 0.2, le même jar s'installe aussi sur un serveur dédié, sans MaLiLib ni Litematica : le serveur garde les zones (par joueur), compte les stockages et fait la répartition. |
| Version | **Minecraft 1.21.11**, la même que les données embarquées dans Survivatica. |
| Répartition | **Instantanée, sans animation**, réécrite directement dans les inventaires. |
| Distribution | Publication possible, **mais pas sur Modrinth** : releases GitHub, comme l'app. Repo `Survivatica/Survivatica-Companion`. |

## 3. Besoin n°1 : liste de farm à jour grâce à une zone de stockage

### Problème actuel
Le HUD Material List de Litematica ne compte comme « disponible » que ce que le joueur **porte sur lui** :
- l'inventaire ;
- les shulkers et les bundles portés ;
- en option, le cache de l'Ender Chest.

Un bloc farmé puis déposé au stockage réapparaît donc comme manquant. Aujourd'hui, il faut cliquer « Ignorer » à la main pour le faire disparaître.

### Ce qu'on veut
- Définir une **zone de stockage** : des coffres, des barils, des doubles coffres ou des shulkers posées.
- La zone se définit par une **boîte** : tout conteneur à l'intérieur compte, y compris ceux ajoutés plus tard.
- Son contenu est **lu dynamiquement**, **en descendant dans les shulkers rangées dans les coffres** (obligatoire). Le comptage est celui de Litematica : un bundle éventuel serait ouvert lui aussi, mais on n'en utilise pas.
- Ce contenu s'**ajoute** à ce que Litematica compte déjà, c'est-à-dire l'inventaire : **disponible = inventaire + zone**. La liste et le HUD se mettent à jour seuls, et « Hide available » cache ce qui est farmé.

### Critères d'acceptation
- CA1.1 : quand je dépose 3 shulkers de stone bricks dans un coffre de la zone, le HUD baisse le « manquant » de stone bricks d'autant, sans autre action de ma part.
- CA1.2 : quand je retire des items de la zone, le « manquant » remonte.
- CA1.3 : un coffre de la zone situé dans un chunk déchargé garde son dernier contenu connu ; il ne compte pas pour 0.
- CA1.4 : rien n'est compté deux fois. Cas à vérifier : un double coffre, ou une shulker portée puis déposée.
- CA1.5 : la zone est sauvegardée par monde et survit à un redémarrage.

## 4. Besoin n°2 : répartition automatique par sous-région

### Entrées
- **Zone d'entrée** : environ 20 à 30 coffres pleins de shulkers, qui contiennent la totalité des blocs. On y ajoute aussi des **shulkers vides**, car la sortie demande plus de shulkers que l'entrée.
- **Sorties** : 1 à 3 coffres pour chaque sous-région du schematic (environ 10 à 15 régions). Une région de 64 shulkers demande au moins 3 coffres simples (81 slots) ou 2 doubles coffres.
- **Plan** : la quantité de chaque item par sous-région.

### Ce que fait l'outil
1. Il calcule la demande par sous-région **en items, pas en blocs**. Par exemple, une double dalle compte pour 2 dalles, et une porte pour 1 item.
2. Il vérifie la faisabilité **avant de toucher à quoi que ce soit** : assez d'items, assez de shulkers vides, assez de place en sortie.
3. Il affiche un **aperçu**, puis exécute après confirmation.
4. Il remplit les shulkers avec exactement les quantités demandées. Une shulker peut mélanger plusieurs items : pas de tri.
5. Il dépose ces shulkers dans les coffres de la bonne région.
6. Le **surplus reste dans la zone d'entrée**.

### Critères d'acceptation
- CA2.1 : pour chaque région et chaque item, la sortie est **exactement** égale à la demande (sauf pénurie : voir Q8).
- CA2.2 : les items sont **conservés**. Le total en entrée avant l'opération est égal au total en entrée après, plus le total des sorties. Rien n'est créé ni perdu.
- CA2.3 : pour 1M de blocs (environ 16 000 stacks), l'exécution se fait en un tick, sans lag perceptible.
- CA2.4 : l'aperçu indique les shulkers par région, les pénuries et le surplus.
- Bonus : renommer les shulkers « R03 · 2/14 » et compacter le surplus pour libérer des shulkers.

## 5. Réponses aux questions fonctionnelles

| # | Question | Réponse |
|---|---|---|
| Q4 | Que compte le « disponible » ? | **Inventaire + zone.** |
| Q5 | Comment définir une zone ? | Par une **boîte** : tout conteneur dedans compte. |
| Q6 | Comment désigner les sorties ? | **Une boîte par sous-région**, avec un **enchaînement région par région** : je sélectionne une boîte, je la valide, et l'outil passe tout seul à la région suivante dans l'ordre de construction. On peut revenir en arrière ou réassigner une région. |
| Q7 | Total ou restant ? | **Le total du schematic.** Ce qui est déjà construit est géré à part. |
| Q8 | Que faire en pénurie ? | **Répartir dans l'ordre de construction.** R01 est servie en entier, puis R02, etc. Pour chaque item, la première région qui manque reçoit ce qui reste, et les suivantes reçoivent 0. L'aperçu liste les manques par région. |
| Q9 | Items non-blocs ou non empilables ? | **Inclus** : seaux, lits, panneaux, entités du schematic (item frames, armor stands…). **Plus tard** : tailles de pile personnalisées, par exemple un seau d'eau empilable à 64. La taille de pile doit donc passer par une **table surchargeable** dès le départ, sans valeur codée en dur. |
| Q10 | Et les bundles ? | **Pas gérés**, on n'en utilise pas. Le comptage du besoin 1 réutilise la fonction de Litematica, qui les ouvre : c'est sans effet tant qu'il n'y en a pas. La répartition, elle, ne vide jamais un bundle ; s'il y en a un en entrée, il reste où il est. |
| Q11 | Couleur ou nom imposé pour les shulkers ? | **Aucun.** N'importe quelle shulker vide fait l'affaire. Le renommage reste un bonus. |
| Q12 | Où publier ? | **Releases GitHub** sur `Survivatica/Survivatica-Companion`, **pas Modrinth**. |

## 6. Choix techno : un mod Fabric client, 1.21.11

### Pourquoi
| Option | Verdict |
|---|---|
| Datapack | ❌ Aucun accès à Litematica ni au HUD, et le bin-packing sur des shulkers imbriquées serait ingérable en mcfunction. |
| Scarpet (Carpet) | ❌ Pas d'accès au HUD Litematica. Il ne ferait que la moitié du besoin. |
| Plugin Paper | ❌ Ne fonctionne pas en solo. |
| Survivatica (Rust) qui édite la sauvegarde | ❌ Ne marche que monde fermé, et la liste ne serait pas dans le HUD. Va contre le principe « le monde n'est jamais écrit ». |
| Bot client (clics automatisés) | ❌ Prendrait des heures pour 1M de blocs, et vanilla ne permet pas de remplir une shulker « en item ». |
| **Mod Fabric** | ✅ Il s'intègre nativement au HUD Litematica, et accède directement au monde du serveur intégré. |

### Les faits vérifiés dans le source de Litematica (`sakura-ryoko/litematica`, branche `LTS/1.21.11`)
- La version est **Litematica 0.26.17**, qui requiert **MaLiLib 0.27.21**. Elle tourne sur Fabric Loader 0.19.5 et Loom 1.17, avec les **mappings officiels Mojang**. Notre mod utilisera les mêmes mappings, ce qui facilitera les mixins.
- `MaterialListUtils.updateAvailableCounts(List<MaterialListEntry>, Player)` est **la seule méthode** qui calcule le « disponible ». Elle y ajoute déjà le cache de l'Ender Chest. → **Il faut un seul mixin**, qui ajoute « + contenu de la zone ».
- `MaterialListUtils.getInventoryItemCounts(Container)` sait déjà descendre dans les shulkers et dans les bundles (y compris imbriqués) et en compter le contenu. → On la **réutilise telle quelle** pour compter la zone : les comptes sont alors identiques à ceux du HUD, par construction. Qu'elle ouvre aussi les bundles n'a aucune importance, puisqu'on n'en utilise pas (Q10).
- `MaterialListUtils.createMaterialListFor(schematic, subRegions)` construit la liste d'items **par sous-région** depuis le schematic chargé. → C'est la demande du besoin 2. Elle est identique au HUD, et il n'y a aucun fichier à exporter depuis Survivatica.

### Ce que le solo simplifie
- **Pas de couche réseau.** Le mod est client et récupère le serveur intégré avec `Minecraft.getSingleplayerServer()`. Tout accès au monde passe par `server.execute(...)`, donc sur le thread serveur, sans risque de concurrence.
- **Pas de mode dégradé.** On lit les vrais block entities, pas un cache rempli à l'ouverture des coffres.
- **Atomicité gratuite.** La répartition s'exécute dans un seul `server.execute` : lire, planifier, vérifier la conservation, écrire. Si une vérification échoue, rien n'est écrit.

### Architecture
```
┌───────────── thread client ─────────────┐         ┌──────── thread serveur intégré ────────┐
│ UI (MaLiLib) : hotkeys, config, zones   │         │ StorageScanner                          │
│  - zone stockage / entrée = boîte(s)    │ execute │  - parcourt les conteneurs des zones    │
│  - sorties = boîte par sous-région      │ ──────► │  - compte via getInventoryItemCounts    │
│ StorageCache (totaux par ItemType)      │ ◄────── │  - toutes les ~20 ticks, chunks chargés │
│ Mixin → updateAvailableCounts += cache  │ totaux  │    seulement (sinon dernier état connu) │
│ Demande par sous-région (Litematica)    │ ──────► │ Distributor                             │
│ Écran d'aperçu → confirmation           │ ◄────── │  - plan → aperçu → exécution atomique   │
└─────────────────────────────────────────┘         └─────────────────────────────────────────┘
Persistance : config JSON par monde (zones, sorties), dans le dossier config du mod.
```

### Algorithme de répartition (résumé)
1. **Inventaire des entrées** : lister toutes les piles, en descendant dans les shulkers. Lister aussi les shulkers vides, et celles qui deviendront vides une fois vidées.
2. **Demande** : pour chaque région, découper chaque item en piles (64, 16 ou 1 selon l'item), puis ranger ces piles par paquets de 27 dans des shulkers (bin-packing trivial, sans tri).
3. **Faisabilité** : on vérifie trois choses.
   - Le stock couvre-t-il la demande de chaque item ? Sinon, on sert les régions dans l'ordre de construction (Q8).
   - Les shulkers disponibles sont-elles assez nombreuses pour toutes les régions ?
   - Chaque région a-t-elle assez de slots de coffres en sortie ?
4. **Exécution** :
   - Vider logiquement toutes les shulkers d'entrée dans un pool.
   - Remplir les shulkers de sortie depuis ce pool et les poser dans les coffres des régions.
   - Remettre le surplus dans des shulkers et dans les coffres d'entrée.
   - **Vérifier que les totaux avant et après sont identiques**, puis écrire.

### Risques et parades
- **Le mixin vise du code interne de Litematica** : un patch de Litematica peut le casser. Parades :
  - un seul point d'injection ;
  - une version de Litematica figée dans les dépendances ;
  - un repli si le mixin ne s'applique pas : le HUD reste vanilla et le mod affiche un avertissement.
- **Intégrité des items** : conservation vérifiée avant l'écriture. Conseil : faire une sauvegarde du monde avant la première répartition.
- **Chunks déchargés lors de la répartition** : exiger que toutes les zones (entrée et sorties) soient chargées, sinon refuser.

## 7. Découpage proposé

1. Squelette du mod : Fabric 1.21.11, mappings Mojang, Java 21, dépendances Litematica 0.26.17 et MaLiLib 0.27.21.
2. Définition et persistance des zones.
3. Besoin 1 : scanner récursif + mixin du HUD. **Premier gain visible.**
4. Besoin 2 : demande par sous-région → plan → aperçu → exécution atomique, avec des tests de conservation.
5. Bonus : renommage des shulkers, compactage du surplus.
