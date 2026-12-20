---
name: pr-test-coverage
description: Diagnosticar y completar la cobertura de tests de un PR abierto y de cada corrección posterior, con tests deterministas, regresión rojo→verde y reglas de inmutabilidad. Usar al abrir o actualizar un PR, al corregir un bug o hallazgo de review/OCR en el PR, y cuando pidan "tests del PR", "cobertura del PR", "añade tests" o revisar los tests antes de cerrar un PR. Siempre se usa junto con la skill tdd.
---

# Cobertura de tests para PRs y sus correcciones

Un test vale por lo que protege: comportamiento observable, no implementación. Esta skill se ejecuta al abrir o actualizar un PR y se repite en cada commit que corrige código, review o hallazgo OCR.

## Skill emparejada: `tdd`

Esta skill y `tdd` (`.claude/skills/tdd/SKILL.md`) van siempre juntas: al activarse cualquiera de las dos, carga también la otra con la herramienta Skill antes de diagnosticar o tocar tests y código. El alcance y la matriz de cobertura salen de aquí; cada test nuevo o corregido sigue el ciclo rojo→verde→refactor y las reglas de seams, anti-patrones y slices verticales de `tdd`. Las reglas de inmutabilidad de esta skill prevalecen sobre el refactor de tests de `tdd` una vez que un test ya pasó en CI.

## 1. Diagnóstico completo

El paso termina con una matriz de comportamiento cambiado contra protección real, sin huecos sin explicar.

1. **Fija el alcance real.** Identifica número de PR, rama head, rama base y HEAD actual. Lee el diff completo de producción (`git diff base...HEAD`), no solo el último commit. Revisa los workflows de test, el runner y las convenciones de test del repo.
2. **Inventaría el comportamiento.** Recorre cada archivo de producción tocado y enumera sus funciones, ramas, estados de error, validaciones y efectos observables. Incluye guards añadidos, cambios de parseo, nulos, listas vacías, reintentos y estados no felices.
3. **Mapea protección existente.** Para cada comportamiento busca el test que lo cubre y comprueba que de verdad lo afirmaría: un test que pasa con cualquier implementación no cuenta. Detecta tests ausentes, tests que solo cubren el camino feliz y tests que ya no ejecutan el código nuevo.
4. **Ejecuta las suites relevantes** con el comando del repo y registra el resultado. Si el entorno no puede ejecutar la suite (por ejemplo Termux sin Android SDK/Gradle), no lo simules: empuja y verifica en CI, y no des por verde nada hasta leer el resultado. Si un módulo o carpeta de tests no se ejecuta en CI por filtros de paths o falta de job, la cobertura no existe: añade el job o el trigger necesario.
5. **Cierra la matriz.** Para cada comportamiento indica: test existente, hueco detectado, test nuevo o ajuste, y resultado local/CI. Si un hueco no se puede cubrir con test automático, justifica por qué y qué verificación manual o de CI lo sustituye.

## 2. Implementación correcta de los tests

- Prueba comportamiento observable (salida, estado, petición generada, excepción), no detalles privados ni orden interno accidental.
- Un test debe fallar por una sola razón de negocio y tener un nombre que describa la conducta.
- Para cada bug corregido añade una prueba de regresión que falle con el código anterior y pase con el arreglo. Si no puedes ejecutar el código anterior, demuestra el fallo con el fixture y deja claro en el reporte cómo se comprobó.
- Para una guarda defensiva cubre el caso inválido (nulo, vacío, ausente, respuesta truncada) y un caso válido que impida que la guarda descarte datos buenos.
- Tests deterministas y aislados: sin red real, relojes, aleatoriedad, orden de ejecución ni estado compartido. Usa interceptor/fake/fixture pequeños; no descargues media ni datos reales.
- Usa el framework y los patrones ya presentes en el repo. No añadas una dependencia nueva si el stack actual resuelve el caso.
- Sin comentarios ni docstrings en tests: el nombre, el fixture y las aserciones deben explicar el caso.
- Ajusta la configuración de test del módulo (source sets, dependencias de test, task de CI) cuando añadas una carpeta de tests nueva. Un test que no se ejecuta en CI no está terminado.
- Antes de cerrar, ejecuta la suite afectada y, si es posible, la de regresión del módulo completo.

## 3. Cada corrección en el código del PR

Cada vez que se modifica producción en el PR (review, hallazgo OCR, bug encontrado al revisar o cambio pedido), repite este ciclo antes de responder o hacer push:

1. Confirma el comportamiento esperado contra el código actual; descarta falsos positivos sin tocar código ni tests.
2. Comprueba si ya existe un test que cubra el caso. Si existe y es correcto, no lo modifiques: corrige producción.
3. Si no existe, añade la prueba de regresión antes o junto al arreglo, con el caso que reproduce el fallo.
4. Aplica el arreglo mínimo, ejecuta la prueba y confirma rojo→verde. En entornos sin ejecución local, deja el test en el commit y verifica el CI antes de afirmar que pasa.
5. Revisa los tests afectados: el arreglo no debe haber debilitado, saltado ni borrado aserciones existentes.
6. Si el arreglo cambia el contrato de forma intencional, trátalo como cambio de especificación según la sección 4, no como un ajuste silencioso del test.

El ciclo termina cuando la corrección tiene una prueba que la habría detectado antes del arreglo y todas las pruebas afectadas pasan en la verificación real.

## 4. Inmutabilidad de los tests

Un test se vuelve **inmutable** cuando afirma comportamiento exigido por el código (contrato) o reproduce un bug ya corregido (regresión) y ha pasado en CI sobre el commit del arreglo o del merge. Dentro de un PR abierto, una prueba de regresión queda bloqueada en cuanto pasa contra el arreglo: los cambios posteriores de review añaden casos nuevos o ajustan producción, no reescriben esa prueba.

Inmutable cubre cuerpo del test, entradas, aserciones, valores esperados, fixtures, snapshots y anotaciones de skip/ignore. Sobre un test inmutable no se permite: cambiar el valor esperado para que pase el código, invertir o vaciar aserciones, cambiar el fixture para ocultar el fallo, saltarlo, borrarlo ni renombrarlo para esconder una regresión.

Solo se puede modificar un test inmutable en estos casos:

- **Cambio de especificación aprobado:** un issue o PR define el nuevo contrato, el dueño lo aprueba explícitamente y el cambio del test va en un commit separado con la justificación y el enlace. Nunca se hace para silenciar un fallo inesperado.
- **Refactor mecánico sin cambio semántico:** renombres de imports, rutas o API mantienen intactas las aserciones y los valores esperados.
- **Causa externa de flakiness:** se corrige el arnés (reloj, puerto, timeout, aislamiento) manteniendo el mismo comportamiento afirmado. Si el valor esperado era incorrecto, es un cambio de especificación.

Si un test inmutable falla y no hay cambio de especificación aprobado, asume regresión de producción y arregla el código. Si aparece un caso borde nuevo en la misma zona, añade un test nuevo; no amplíes ni reescribas el inmutable.

## 5. Cierre y reporte

Antes de handback, informa de:

- Comportamientos cambiados y su test (existente o nuevo), con el resultado real local y/o de CI.
- Tests inmutables existentes que se tocaron, motivo aprobado y commit; lo normal es que sean cero.
- Huecos que quedan sin cobertura automática y por qué.
- Estado de CI: no afirmes que pasa sin haber leído el resultado.
- Si el PR sigue abierto y hay watcher activo, no lo dupliques ni lo cierres al terminar un wake normal.
