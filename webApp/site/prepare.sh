#!/bin/sh
# What wrangler.toml deploys: the built page with the game's files of this computer beside it, so that nobody has to choose them. Only for a site behind a
# password. The distribution itself stays without them.
set -e
cd "$(dirname "$0")/../.."
./gradlew :webApp:wasmJsBrowserDistribution
rm -rf webApp/build/deploy
cp -R webApp/build/dist/wasmJs/productionExecutable webApp/build/deploy
mkdir webApp/build/deploy/game-data
find game-data -maxdepth 1 -type f \( -iname 'frontier.exe' -o -iname '*.ovl' -o -iname '*.grf' \) -exec cp {} webApp/build/deploy/game-data/ \;
ls webApp/build/deploy/game-data > webApp/build/files.txt
mv webApp/build/files.txt webApp/build/deploy/game-data/files.txt
