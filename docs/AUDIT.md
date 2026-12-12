# WP0 • 1f2018b
Cinque file. Android 26–35, Java 17, AGP 8.7.3. MainActivity accorpa UI, RFCOMM, parser e demo. Nessun test automatico o persistenza. Actions compila solo debug. Il filtro del campo manuale permette qualsiasi DID 22 e il trasporto non applica una seconda verifica. Il decoder RPM accetta un byte mancante. Il log cresce senza limite. Nessuna prova per 220434 e 220432 sulla CX-3.
 
Priorità per la migrazione
1. Limitare i comandi al confine del trasporto, eliminare input arbitrario e DID incerti.
2. Separare protocollo e simulatore dalla piattaforma, verificare risposte troncate e bitmap.
3. Gestire la sessione in primo piano e isolare i dati simulati da quelli reali.
4. Verificare APK, test e privacy prima della prova fisica. Repository pubblico al controllo iniziale.
