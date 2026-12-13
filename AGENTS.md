# Istruzioni di progetto
- Il coordinatore mantiene docs/PLAN.md, CHANGELOG.md e i criteri di accettazione. Rivedere le modifiche prima di integrarle.
- Protocollo e sicurezza devono motivare ogni comando con fonte e test negativo. Rifiutare input arbitrari, scritture ECU, cancellazione guasti e attuazioni. Distinguere standard, ipotesi e conferme fisiche in docs/PIDS.md.
- Bluetooth deve limitare dimensione e durata delle risposte e chiudere il socket a fine sessione. Nessuna scansione di dispositivi non associati.
- Android e UX mantengono il simulatore senza permessi, l'origine sempre visibile e i dati mancanti distinti dallo zero.
- Analytics documenta unità, campioni mancanti e compatibilità WP9. Nessun identificativo o percorso reale nei commit.
- QA esegue test JVM e build descritti nel README. Registrare errori e limiti in docs/TESTS.md. Nessuna equivalenza fra simulazione e prova su veicolo.
- DevOps verifica firma e manifest. Tenere APK, chiavi e registrazioni fuori da Git. Non cambiare visibilità del repository.


## Release discipline
For every functional revision increment Android versionName and versionCode monotonically. Include version, build number and commit in APK and ZIP names; show version prominently in the app and build/commit in app information. Update CHANGELOG.md with actual changes and test status. Publish a versioned GitHub Release with APK after successful automated tests; distinguish CI success from physical vehicle validation. Never reuse a released version for changed functionality. Documentation-only commits need not increment the app version. Preserve user data and read-only diagnostic defaults.
