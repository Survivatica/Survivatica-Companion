#!/usr/bin/env bash
# Release notes for version $1, from versions/*.properties. Used by .github/workflows/release.yml.
set -euo pipefail
version="$1"
cd "$(dirname "$0")/.."

prop() { grep "^$2=" "versions/$1.properties" | cut -d= -f2-; }

cat <<NOTES
Mod Fabric qui accompagne [Survivatica](https://github.com/Survivatica/Survivatica) en survie, **en solo et sur serveur** :

- **Liste de farm** : le contenu de ta zone de stockage, shulkers comprises, compte comme « disponible » dans la Material List de Litematica (disponible = inventaire + zone).
- **Répartition** : les blocs de la zone d'entrée sont rangés instantanément dans des shulkers, par sous-région du schematic, dans les coffres de sortie. L'écran de répartition s'ouvre avec \`K + P\` et celui des zones avec \`K + Z\`.

Mode d'emploi complet : [README](https://github.com/Survivatica/Survivatica-Companion#readme).

## Téléchargement

Prends **le jar de ta version de Minecraft** :

- **Côté client** (solo ou multijoueur) : mets-le dans \`mods/\` avec **Fabric API**, **MaLiLib** et **Litematica** (versions minimales ci-dessous).
- **Côté serveur** (multijoueur) : mets **le même jar** dans \`mods/\` du serveur avec **Fabric API** seulement. Les options sont dans \`config/survivatica-server.json\` (voir le README).

| Minecraft | Fichier | MaLiLib | Litematica |
|---|---|---|---|
NOTES

for f in $(ls versions/*.properties | sort -V); do
  mc=$(basename "$f" .properties)
  range=$(prop "$mc" minecraft_range | sed -e 's/>=//; s/ <=/ – /')
  echo "| $range | \`survivatica-companion-$version+mc$mc.jar\` | $(prop "$mc" malilib_version)+ | $(prop "$mc" litematica_version)+ |"
done

cat <<NOTES

> Avant la première répartition, fais une sauvegarde du monde.
NOTES
