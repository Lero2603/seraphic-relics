timeout 280 ./gradlew runClientGameTest --offline --no-configuration-cache -Pshots="$1" -Pseed="${2:-lero1}" -PfilmOut="$(pwd -W)/${OUT:-shots}" > film_$1.log 2>&1; echo exit $?
grep -E -A2 'FILM|error:|BUILD|Caused|Exception' film_$1.log | cut -c1-220 | head -40; ls "${OUT:-shots}"
