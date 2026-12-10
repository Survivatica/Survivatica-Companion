# Workflow git et CI

## Branches

### Phase 1 : démarrage (en cours)
- On travaille **directement sur `dev`**.
- **Un commit et un push sur `dev` à chaque grosse étape.** Cette phase couvre au minimum le squelette du mod et la définition et la persistance des zones, peut-être davantage.
- `main` reste en l'état, avec le cadrage seul.

### Phase 2 : projet structuré (date à décider)
1. Une **PR `dev` → `main`** marque le passage en phase 2.
2. Ensuite, **une branche par grosse feature** (`feature/<nom>`), qui part de `dev` et revient dans `dev` par une PR.
3. Quand toutes les PR vers `dev` sont propres, on fait une **PR `dev` → `main`**.

```
feature/xxx ──PR──► dev ──PR (quand tout est clean)──► main
```

## CI (prévue, à ne PAS mettre en place avant les grosses features)

| Déclencheur | Jobs |
|---|---|
| PR ou push sur `dev` | Tests + build du mod (`./gradlew build`) |
| Merge sur `main` | Build du mod + **release GitHub automatique** avec le jar |

Pistes pour les tests :
- tests unitaires JUnit sur la logique pure : plan de répartition, bin-packing, conservation des items, règle de pénurie ;
- tests en jeu existants (`xvfb-run -a ./gradlew runClientGameTest`, source set `src/gametest`), qui tournent aussi en CI Linux grâce à Xvfb.

Publication : uniquement sur les **releases GitHub**, pas sur Modrinth.
