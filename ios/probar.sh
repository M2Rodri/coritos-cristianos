#!/bin/bash
# Corre las pruebas en el iPhone simulado de GitHub: bash probar.sh -only-testing:...
# A veces, en esas Mac, el simulador no responde a tiempo y las pruebas ni empiezan. Solo en ese caso se intenta otra vez,
# hasta tres: una prueba que empezó y falló no se repite nunca.
set -o pipefail
for intento in 1 2 3; do
  rm -rf build/Pruebas.xcresult
  xcodebuild test-without-building -project Coritos.xcodeproj -scheme Coritos \
    -destination 'platform=iOS Simulator,name=iPhone 17' -derivedDataPath build -resultBundlePath build/Pruebas.xcresult "$@" 2>&1 \
    | tee build/pruebas.txt | grep --line-buffered -E 'error|Test Case|Test Suite|XCTAssert|\*\* |Executed'
  resultado=$?
  [ $resultado = 0 ] && exit 0
  grep -q 'failed to initialize for UI testing' build/pruebas.txt || exit $resultado
  grep -q "Test Case .*PruebasPantalla.* started" build/pruebas.txt && exit $resultado
  echo "El simulador no respondió (intento $intento)."
done
exit $resultado
