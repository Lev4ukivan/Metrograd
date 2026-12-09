# Запуск «Метрограда» из JAR

В проекте есть два сценария запуска.

## Запуск из корневой папки проекта

1. Убедитесь, что установлен JDK 16 и команда `java` доступна в `PATH`.
2. Оставьте папку `data` рядом с `RUN-METROGRAD.bat`.
3. Дважды щёлкните `RUN-METROGRAD.bat`.

Если JAR ещё не собран, батник автоматически вызовет `gradlew.bat jar`, а затем запустит файл `build/libs/Metrograd.jar`. При первой сборке требуется интернет: Gradle скачает дистрибутив и зависимости. Если JAR уже существует в корне проекта или в `build/libs`, повторная сборка не выполняется.

## Запуск из готового консольного дистрибутива

Для подготовки переносимой папки выполните в IntelliJ IDEA задачу Gradle `distribution → consoleDistributionZip`. Полученный архив находится в `build/distributions`. Распакуйте его целиком и запустите `RUN-METROGRAD.bat`. В этом архиве JAR и `data/reference` уже лежат рядом, поэтому Gradle для запуска не требуется.

## Ручной запуск

Из корневой папки проекта:

```powershell
.\gradlew.bat jar
java -Dfile.encoding=UTF-8 -jar build\libs\Metrograd.jar
```

Из готового консольного дистрибутива:

```powershell
java -Dfile.encoding=UTF-8 -jar Metrograd.jar
```

Дополнительные режимы:

```powershell
java -jar Metrograd.jar --check-reference
java -jar Metrograd.jar --demo
```

Не переносите JAR отдельно от `data/reference`: справочные файлы загружаются относительно текущего каталога.
