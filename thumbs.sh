#!/bin/bash
# Rigenera le miniature dei paesaggi. Da rifare quando cambia un disegno, prima di build.sh. Serve ImageMagick.
set -e; cd "$(dirname "$0")"; ./test.sh compila; L=$(printf '%s:' "$PWD"/libs/*.jar)${ANDROID_SDK:-${ANDROID_HOME:-$HOME/sdk}}/platforms/android-36/android.jar
i=0; for n in primavera estate autunno autunno estate estate primavera inverno tramonto autunno primavera; do java -Dtag=t -Dkind=$i -Donly=$n -Xmx1200m -cp "tc:$L" org.junit.runner.JUnitCore it.stagioni.wallpaper.Shots | grep -E 'Fail|rror' & i=$((i+1)); done; wait
cut(){ convert shots/t$1$2.png -crop 720x500+0+$3 +repage -resize 540x -quality 88 res/drawable-nodpi/t$1.jpg; }
cut 0 primavera 640; cut 1 estate 625; cut 2 autunno 690; cut 3 autunno 825; cut 4 estate 560; cut 5 estate 780; cut 6 primavera 660; cut 7 inverno 640; cut 8 tramonto 850; cut 9 autunno 860; cut 10 primavera 660
# scura apposta: alcuni telefoni scelgono il colore dell'orologio della schermata di blocco da questa immagine
java -Dtag=n -Dkind=3 -Donly=notteEstate -Xmx1200m -cp "tc:$L" org.junit.runner.JUnitCore it.stagioni.wallpaper.Shots >/dev/null; convert shots/n3notteEstate.png -resize 360x -quality 88 res/drawable/anteprima.jpg
