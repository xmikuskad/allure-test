# Spring Boot + Allure: smerovanie platieb

[Otvoriť Allure Report](https://xmikuskad.github.io/allure-test/)

Ukážka sprintového dema: jeden vstup prejde cez Spring MVC v dvoch samostatných kontextoch. V oboch je aktívny profil `demo` s lokálnou implementáciou adresára klientov a integrácie Clearing Gateway. Kód aplikácie nikam externe nevolá. Pred a Po sú dve implementácie pravidla v tej istej ukážke, nie dva commity cudzej aplikácie.

- **So zadanou krajinou:** krajina klienta SK a domáce smerovanie sa zmenia na CZ a SEPA.
- **Bez zadanej krajiny:** zostáva SK a domáce smerovanie.
- V oboch prípadoch ostáva verejná odpoveď HTTP 202 `ACCEPTED`. Sumy a mena sa nemenia.

V Allure otvor **Test cases → 01 · Zadaná krajina určuje smerovanie platby**. Popis hovorí, čo sa mení. V kroku **Porovnať verejný výsledok a výstup do integrácie** je klikateľná HTML príloha **Pred → Po: čo sa zmenilo**. Samostatné kroky Pred a Po obsahujú JSON zachytený na rozhraní mockovanej služby. Obe revízie sa overujú proti vlastnému očakávaniu, takže správna zmena nie je neúspešný test.

## Lokálne

Vyžaduje JDK 21, Maven a Node.js 24.

```sh
mvn clean verify
npx --yes allure@3.33.0 generate target/allure-results -c allurerc.mjs -o allure-report
find allure-report -name index.html
```

Otvorte vygenerovaný `index.html`. Na experiment s HTTP namiesto MockMvc:

```sh
mvn spring-boot:run -Dspring-boot.run.profiles=demo -Dspring-boot.run.arguments=--transfer.revision=AFTER
curl -i http://localhost:8080/transfers -H 'Content-Type: application/json' \
  -d '{"customerId":"demo-customer","amount":125.00,"destinationCountry":"CZ"}'
```

Workflow na `master` publikuje report až po úspešných testoch. Ak Pages ešte nie je aktivované, v **Settings → Pages → Build and deployment → Source** zvoľte **GitHub Actions**. Vygenerované samostatné HTML je zároveň súčasťou artefaktu `allure-html`.
