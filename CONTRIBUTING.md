# Workflow git et CI

## Branches

Le démarrage se faisait directement sur `dev`. Cette phase est terminée depuis la première PR `dev` → `main` (v0.1.0).

Le fonctionnement maintenant :
1. **Une branche par grosse feature** (`feature/<nom>`), qui part de `dev` et revient dans `dev` par une PR.
2. Quand toutes les PR vers `dev` sont propres : **PR `dev` → `main`**.
3. Un merge sur `main` **publie une release** si `mod_version` (dans `gradle.properties`) n'a pas encore de release. Pour publier, il faut donc augmenter `mod_version` dans la PR vers `main`.

```
feature/xxx ──PR──► dev ──PR (quand tout est clean)──► main ──► release v<mod_version>
```

## CI (GitHub Actions)

| Workflow | Déclencheur | Ce qu'il fait |
|---|---|---|
| `ci.yml` | push sur `dev`, PR vers `dev` | Pour **chaque version de Minecraft** (`versions/*.properties`) : build et tests unitaires, puis tests en jeu sous Xvfb (à partir de 1.21.4). Les jars sont en artefacts. |
| `release.yml` | push sur `main` | **Release GitHub `v<mod_version>`** avec un jar par version, des notes générées par `scripts/release-notes.sh`. Rien n'est publié si la release existe déjà. |

Pour ne rien construire deux fois :
- une PR `dev` → `main` n'a pas de CI à elle, car GitHub y affiche les checks du push sur `dev`, qui portent sur le même commit ;
- la release **réutilise les jars de ce run CI**. Elle ne les reconstruit que si elle ne le trouve pas, par exemple après un squash merge. Pour éviter ce cas, mieux vaut merger les PR vers `main` avec un **merge commit**.

Publication : uniquement sur les **releases GitHub**, pas sur Modrinth.
