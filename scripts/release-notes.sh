#!/usr/bin/env bash
# Release notes for version $1, from versions/*.properties. Used by .github/workflows/release.yml.
set -euo pipefail
version="$1"
cd "$(dirname "$0")/.."

prop() { grep "^$2=" "versions/$1.properties" | cut -d= -f2-; }

cat <<NOTES
Mod Fabric **client** qui accompagne [Survivatica](https://github.com/Survivatica/Survivatica) en survie solo :

- **Liste de farm** : le contenu de ta zone de stockage, shulkers comprises, compte comme « disponible » dans la Material List de Litematica (disponible = inventaire + zone).
- **Répartition** : les blocs de la zone d'entrée sont rangés instantanément dans des shulkers, par sous-région du schematic, dans les coffres de sortie. Aperçu \`K + P\`, exécution \`K + D\`.

Mode d'emploi complet : [README](https://github.com/Survivatica/Survivatica-Companion#readme).

## Téléchargement

Prends **le jar de ta version de Minecraft**, puis mets-le dans \`mods/\` avec **Fabric API**, **MaLiLib** et **Litematica** (versions minimales ci-dessous).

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
