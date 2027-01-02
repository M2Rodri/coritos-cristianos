#!/bin/bash
# Corre las pruebas en el iPhone simulado de GitHub: bash probar.sh -only-testing:...
# A veces, en esas Mac, el simulador no responde a tiempo y las pruebas ni empiezan. Solo en ese caso se intenta otra vez,
# hasta tres: una prueba que empezó y falló no se repite nunca.
set -o pipefail

# Si la app se queda trabada, trabajando sin parar, deja escrito en qué.
vigilar() {
  local seguidas=0
  while sleep 10; do
    local id uso
    id=$(pgrep -x Coritos | head -1)
    [ -z "$id" ] && { seguidas=0; continue; }
    uso=$(ps -o %cpu= -p "$id" | tr ',' '.' | cut -d. -f1)
    [ "${uso:-0}" -ge 80 ] && seguidas=$((seguidas + 1)) || seguidas=0
    if [ $seguidas = 6 ]; then
      echo "La app lleva un minuto trabajando sin parar ($uso %):"
      sample "$id" 3 -file build/trabada.txt > /dev/null 2>&1
      grep -E '^ +[+!:| ]*[0-9]+ ' build/trabada.txt | head -150 | cut -c 1-220
    fi
  done
}
vigilar &
vigia=$!
trap 'kill $vigia' EXIT

telefono="name=iPhone 17"
[ -n "$IPHONE" ] && telefono="id=$IPHONE"
for intento in 1 2 3; do
  rm -rf build/Pruebas.xcresult
  xcodebuild test-without-building -project Coritos.xcodeproj -scheme Coritos \
    -destination "platform=iOS Simulator,$telefono" -derivedDataPath build -resultBundlePath build/Pruebas.xcresult "$@" 2>&1 \
    | tee build/pruebas.txt | grep --line-buffered -E 'error|Test Case|Test Suite|XCTAssert|\*\* |Executed'
  resultado=$?
  [ $resultado = 0 ] && exit 0
  grep -q 'failed to initialize for UI testing' build/pruebas.txt || exit $resultado
  grep -q "Test Case .*PruebasPantalla.* started" build/pruebas.txt && exit $resultado
  echo "El simulador no respondió (intento $intento)."
done
exit $resultado
