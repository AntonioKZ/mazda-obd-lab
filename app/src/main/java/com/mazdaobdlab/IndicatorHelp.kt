package com.mazdaobdlab

/**
 * Complete, testable inventory of every tappable indicator in Sport, Consumi, Grafici e Accelerazioni. Text is deliberately explicit about source and uncertainty:
 * a tooltip must never turn an estimate or a visual band into a diagnosis.
 */
internal data class IndicatorHelp(
    val id: String,
    val title: String,
    val unit: String,
    val source: String,
    val measures: String,
    val practical: String,
    val typical: String,
    val warning: String
)

internal data class IndicatorHelpRequest(
    val help: IndicatorHelp,
    val currentValue: String,
    val quality: String = "",
    val extra: String = ""
)

private fun help(
    id: String, title: String, unit: String, source: String, measures: String,
    practical: String, typical: String,
    warning: String = "Valore informativo: da solo non è una diagnosi. Apri i dettagli solo da fermo o da passeggero."
) = IndicatorHelp(id, title, unit, source, measures, practical, typical, warning)

internal object IndicatorHelpCatalog {
    val all: Map<String, IndicatorHelp> = listOf(
        help("speed", "Velocità veicolo", "km/h", "PID OBD 010D, letto dalla centralina motore.",
            "Velocità stradale rilevata dal veicolo.", "Serve per guida, rapporti marcia, consumi e potenza dinamica.",
            "0 da fermo; in marcia dipende dalla strada. Può differire leggermente dal GPS."),
        help("gear", "Marcia inserita", "N, 1–6", "PID 01A4 quando fresco; altrimenti stima da rapporto giri/velocità calibrato sui log reali.",
            "Marcia attualmente inserita, oppure la marcia più probabile se il dato letto non è fresco.",
            "Aiuta a collegare giri, carico, consumi e potenza alla marcia usata.",
            "N/folle da fermo, 1–6 in marcia. In cambio marcia o con frizione premuta la stima può essere incerta.",
            "Controlla sempre la dicitura sotto il numero: «letta da 01A4» è diversa da «stimata». Non è una diagnosi del cambio."),
        help("rpm", "Regime motore", "rpm (giri/min)", "PID OBD 010C.",
            "Quanti giri al minuto compie l'albero motore.", "Indica regime, carico relativo e zona di lavoro del diesel.",
            "Minimo caldo indicativo circa 700–900 rpm; guida normale spesso 1.300–2.800 rpm. Zone gialla/rossa dell'app sono solo visive.",
            "Le soglie colorate non sono limiti ufficiali Mazda. Un regime anomalo va valutato con sintomi e altri dati."),
        help("coolant", "Temperatura refrigerante (acqua)", "°C", "PID OBD 0105.",
            "Temperatura del liquido di raffreddamento motore.", "Mostra riscaldamento e stabilità termica; influenza anche la stima di potenza.",
            "A regime spesso circa 82–96 °C su questa auto nei log; a freddo segue circa la temperatura ambiente. Valori indicativi.",
            "Se sale rapidamente o supera stabilmente l'intervallo abituale, fermati in sicurezza e verifica: il tooltip non sostituisce spie e manuale."),
        help("oil", "Temperatura olio motore", "°C", "PID OBD 015C, se dichiarato dalla centralina.",
            "Temperatura dell'olio motore rilevata o modellata dalla centralina.",
            "L'olio si scalda più lentamente dell'acqua: utile prima di chiedere molto carico e per confronti a caldo.",
            "A caldo spesso circa 85–110 °C nei log; più alta sotto carico prolungato. Valori indicativi, non limiti ufficiali.",
            "Non è pressione olio: non dice se la lubrificazione è sufficiente. Spia olio accesa richiede arresto e verifica immediata."),
        help("ratio", "Rapporto giri/velocità", "rpm per km/h", "Calcolo giri PID 010C divisi per velocità PID 010D.",
            "Quanti giri motore corrispondono a ogni km/h nella marcia attuale.",
            "È la firma usata per stimare la marcia: marce basse hanno rapporto alto, marce alte rapporto basso.",
            "Centri appresi indicativi CX-3: circa 115, 60, 40, 28, 22 e 18 rpm/(km/h) dalla 1ª alla 6ª.",
            "Con frizione premuta, folle, pattinamento o cambio in corso il rapporto non identifica una marcia certa."),
        help("power", "Potenza stimata motore", "kW e CV", "Modello: portata gasolio 019D/015E × energia del diesel × rendimento stimato, con controllo MAF/AFR e dinamica veicolo.",
            "Potenza meccanica stimata all'albero motore; 1 kW equivale a circa 1,36 CV.",
            "Utile per confrontare accelerazioni, marce e condizioni, e vedere picco sessione/viaggio.",
            "Al minimo pochi kW; in accelerazione può salire a decine di kW. L'incertezza mostrata fa parte del dato.",
            "Non è una prova al banco e non misura direttamente la coppia. Calibrazione e massa possono spostare il risultato."),
        help("power_cv", "Potenza stimata in cavalli", "CV", "Conversione della potenza stimata in kW: CV = kW × 1,3596.",
            "La stessa potenza stimata espressa in cavalli metrici.", "Comoda per confronto con la potenza dichiarata dell'auto.",
            "Segue la curva kW: non è una seconda misura indipendente.",
            "Non è una prova al banco; vale la stessa incertezza della potenza in kW."),
        help("wheel_power", "Potenza stimata alle ruote", "kW (o CV)", "Potenza motore stimata moltiplicata per rendimento trasmissione assunto 88%.",
            "Quota stimata che arriva alle ruote dopo le perdite di cambio e trasmissione.",
            "È più vicina alla potenza che accelera l'auto, ma dipende dall'ipotesi sulle perdite.",
            "Indicativamente circa 12% sotto la potenza motore stimata in questa app.",
            "Il rendimento trasmissione reale varia con marcia, temperatura e carico: valore stimato, non misurato."),
        help("torque", "Coppia stimata", "Nm", "Calcolo da potenza stimata e regime: Nm = kW × 9549 / rpm.",
            "Forza torsionale stimata all'albero motore.", "Spiega la spinta ai bassi/medi regimi tipica del diesel.",
            "Cresce con carico e turbo; al minimo è bassa. Segue l'incertezza della potenza.",
            "Non è coppia misurata da sensore o banco prova."),
        help("map", "MAP — pressione collettore", "kPa assoluti", "PID OBD 0187, canale MAP A.",
            "Pressione assoluta dell'aria nel collettore di aspirazione, dopo il turbo.",
            "Circa 100 kPa è pressione atmosferica; sopra significa sovralimentazione effettiva.",
            "Nei log: circa 86–264 kPa. A riposo/minimo vicino alla pressione ambiente, sotto carico sale.",
            "Confrontala con boost richiesto solo a campioni allineati nel tempo: nei transitori uno sfasamento può sembrare un deficit."),
        help("boost", "Boost richiesto", "kPa assoluti", "PID OBD 0170, canale turbo A richiesto dichiarato dalla maschera.",
            "Pressione di sovralimentazione che la centralina richiede al turbo.",
            "Confrontata con MAP aiuta a vedere se il turbo segue la richiesta.",
            "Nei log fino a circa 251 kPa. La centralina non dichiara qui un canale boost effettivo separato.",
            "È una richiesta, non la misura effettiva: per l'effettiva usa MAP. Differenze brevi nei transitori non sono diagnosi."),
        help("rail", "Pressione rail carburante", "bar", "PID OBD 016D, pressione effettiva convertita da kPa a bar.",
            "Pressione del gasolio nel rail common-rail che alimenta gli iniettori.",
            "Sale con carico e giri; serve a iniezioni precise e potenza.",
            "Minimo caldo nei log circa 400 bar; sotto forte carico fino a circa 1.990 bar. Valori indicativi.",
            "Non aprire mai linee ad alta pressione. Valori anomali richiedono diagnosi professionale, non prove fai-da-te."),
        help("pedal", "Pedale acceleratore", "%", "PID OBD 0149, posizione pedale D.",
            "Quanto stai premendo l'acceleratore secondo il sensore pedale.",
            "È la richiesta del guidatore: aiuta a interpretare turbo, rail, consumi e potenza.",
            "0% a pedale rilasciato, 100% a fondo. Non coincide sempre con carico motore effettivo.",
            "La centralina può limitare la risposta per protezione, trazione o rigenerazione: pedale alto non prova un guasto."),
        help("egt", "EGT1 — temperatura gas di scarico", "°C", "PID OBD 0178, sensore EGT1 dichiarato dalla maschera.",
            "Temperatura dei gas di scarico nel punto del primo sensore.",
            "Sale con carico e durante rigenerazione DPF; utile per seguire lo stato termico dello scarico.",
            "Nei log circa 96–771 °C a seconda di carico/rigenerazione. Valori fortemente dipendenti dalle condizioni.",
            "Non è temperatura del DPF intero né una soglia di sicurezza ufficiale. Confronta solo condizioni simili."),
        help("instant_consumption", "Consumo istantaneo", "L/100 km", "Calcolo portata carburante L/h × 100 / velocità km/h, mostrato sopra circa 5 km/h.",
            "Consumo stimato in questo istante se continuassi così.", "Mostra effetto di accelerazioni, salite, marcia e velocità.",
            "Può oscillare molto: basso in rilascio, alto in accelerazione o salita. La media viaggio è più significativa.",
            "È una stima da portata OBD, non misura alla pompa. A bassa velocità diventa instabile e viene nascosto."),
        help("ecu_voltage", "Tensione centralina ECU", "V", "PID OBD 0142, tensione modulo di controllo.",
            "Tensione di alimentazione vista dalla centralina motore.", "Con motore acceso indica soprattutto ricarica alternatore; a riposo aiuta a valutare batteria.",
            "Motore acceso spesso circa 13,5–14,8 V; a riposo batteria carica circa 12,4–12,8 V. Valori indicativi.",
            "Non è un test completo batteria/alternatore: servono misura a riposo, avviamento e carico elettrico."),
        help("adapter_voltage", "Tensione adattatore OBD", "V", "Comando ELM ATRV letto dall'adattatore V-Linker.",
            "Tensione presente sul connettore OBD secondo l'adattatore.", "Controllo rapido di alimentazione e ricarica, confrontabile con tensione ECU.",
            "Simile alla tensione ECU; piccole differenze sono normali per punto di misura e precisione adattatore.",
            "ATRV è indicativo e aggiornato lentamente: non usarlo da solo per condannare batteria o alternatore."),
        help("dpf_trigger", "DPF trigger rigenerazione", "% normalizzato", "PID OBD 018B, byte grezzo × 100 / 255; byte originale conservato nel log.",
            "Indicatore normalizzato di avvicinamento alla rigenerazione DPF calcolato dalla centralina.",
            "Sale con uso e scende dopo rigenerazione; aiuta a prevedere quando potrebbe partire.",
            "Nei log recenti circa 9–26%. Non è percentuale fisica di intasamento del filtro.",
            "Non forzare rigenerazioni da questo solo numero e non interpretarlo come grammi di fuliggine."),
        help("dpf_pm", "DPF PM_ACC", "g/L", "DID Mazda 22042C su PCM 7E0→7E8, sola lettura.",
            "Stima centralina della fuliggine accumulata nel DPF per litro di volume filtro.",
            "Segue accumulo e calo dopo rigenerazione; utile in trend a condizioni confrontabili.",
            "Nei log recenti circa 0,18–1,49 g/L, con picchi modellati sotto carico. Valori indicativi per questa auto.",
            "È un modello centralina, non pesata diretta della fuliggine. Scala da confrontare con strumento riferimento."),
        help("dpf_distance", "Distanza dall'ultima rigenerazione", "km", "DID Mazda 220434 su PCM 7E0→7E8, sola lettura.",
            "Chilometri percorsi dall'ultima rigenerazione DPF conteggiata.",
            "Insieme a trigger e PM_ACC mostra quanto manca statisticamente alla prossima rigenerazione.",
            "Media storica letta circa 322 km tra rigenerazioni; il singolo intervallo varia con percorso e temperatura.",
            "Superare la media non prova un guasto: conta anche trigger, flag rigenerazione e condizioni d'uso."),
        help("dpf_distance_count", "DPF: distanza e contatore rigenerazioni", "km e numero", "DID Mazda 220434 per distanza e 220432 per contatore, sola lettura.",
            "Km dall'ultima rigenerazione e numero totale di rigenerazioni registrate dalla centralina.",
            "Se il contatore aumenta, una rigenerazione è stata conteggiata; la distanza riparte bassa.",
            "Contatore recente 348; distanza recente fino a circa 136 km. Media storica circa 322 km.",
            "Il contatore da solo non dice se il DPF è sano: servono trend, pressione differenziale e condizioni."),
        help("flow", "Portata carburante", "L/h", "PID 019D in g/s convertito con densità diesel assunta 0,835 kg/L, oppure PID 015E L/h se usato come fallback.",
            "Quanto gasolio il motore sta consumando in un'ora a quel ritmo.",
            "Base per consumo istantaneo, litri viaggio e potenza stimata.",
            "Minimo caldo indicativamente sotto circa 1 L/h; sotto carico sale a diversi L/h.",
            "È portata stimata/riportata da centralina, non flussimetro esterno né misura alla pompa."),
        help("fuel_level", "Livello serbatoio", "% e litri stimati", "PID OBD 012F; litri = percentuale × capacità serbatoio impostata.",
            "Livello carburante rilevato dal galleggiante e litri approssimati nel serbatoio.",
            "Serve per autonomia stimata e controllo rifornimento.",
            "In marcia può oscillare per sbattimento e pendenza; da fermo in piano è più stabile.",
            "Percentuale e capacità non sono tarate alla pompa: autonomia e litri sono stime."),
        help("range", "Autonomia stimata", "km", "Calcolo litri stimati nel serbatoio × 100 / consumo medio disponibile.",
            "Chilometri percorribili stimati prima di restare senza carburante, se il consumo medio resta simile.",
            "Aiuta a decidere il rifornimento, soprattutto confrontandola con il viaggio previsto.",
            "Cambia con livello, capacità impostata e consumo medio usato; in salita o traffico può ridursi rapidamente.",
            "Non è autonomia ufficiale Mazda e non include una riserva garantita: non arrivare a zero fidandoti di questo numero."),
        help("session_scope", "Accumulatore Sessione", "km, L, tempo", "Integrazione velocità e portata da quando la sessione/connessione è stata azzerata.",
            "Totali da inizio sessione corrente dell'app/connessione.", "Confronta il tratto appena guidato senza perdere viaggio e rifornimento.",
            "Si azzera con Reset sessione; disconnessioni brevi possono lasciare buchi non integrati.",
            "Distanza e litri sono integrati da campioni OBD, non da odometro/pompa."),
        help("trip_scope", "Accumulatore Viaggio", "km, L, tempo", "Integrazione velocità e portata dell'accumulatore viaggio, con reset separato.",
            "Totali del viaggio che hai deciso di misurare.", "È il riferimento principale per consumo medio e costo di un percorso.",
            "Reset viaggio conserva il viaggio precedente per confronto. Buchi di connessione non vengono inventati.",
            "Media affidabile solo con distanza sufficiente e campioni continui."),
        help("refuel_scope", "Accumulatore da rifornimento", "km, L, tempo", "Integrazione velocità e portata da quando premi «Ho rifornito».",
            "Totali dall'ultimo rifornimento dichiarato.", "Confronta litri stimati con litri reali alla pompa per calibrare mentalmente l'app.",
            "Va azzerato manualmente al rifornimento; l'app non sa da sola quanti litri hai messo.",
            "Se dimentichi il reset, il confronto col pieno perde significato."),
        help("distance", "Chilometri accumulati", "km", "Integrazione trapezoidale della velocità OBD 010D tra campioni validi.",
            "Distanza stimata percorsa nell'accumulatore scelto.", "Base per consumo medio, velocità media e costo chilometrico.",
            "Campioni mancanti o intervalli lunghi non vengono riempiti: la distanza può restare indietro.",
            "Non sostituisce odometro PCM/quadro per manutenzione o documenti."),
        help("average_consumption", "Consumo medio", "L/100 km", "Litri integrati × 100 / chilometri integrati, solo su tratti con entrambi i dati.",
            "Consumo medio stimato dell'accumulatore scelto.", "Confronta percorsi, stile di guida, stagione e baseline a condizioni simili.",
            "Compare dopo almeno circa 0,1 km accoppiati; su tratti brevi è molto variabile.",
            "Non è misura alla pompa: per il consumo reale servono pieno-pieno, km odometro e litri erogati."),
        help("litres", "Litri stimati usati", "L", "Integrazione della portata carburante nel tempo.",
            "Gasolio stimato consumato nell'accumulatore scelto.", "Serve per costo, media e confronto col rifornimento reale.",
            "Segue la portata OBD e la densità assunta quando il dato è in g/s.",
            "Non è il totale erogato dalla pompa e può differire per taratura centralina/densità."),
        help("cost", "Costo carburante stimato", "€", "Litri stimati × prezzo gasolio impostato in Impostazioni/reset.",
            "Costo stimato del carburante usato nell'accumulatore scelto.", "Traduce consumi in euro per viaggio/sessione/rifornimento.",
            "Se il prezzo non è impostato mostra —. Aggiorna il prezzo a ogni rifornimento per confronti sensati.",
            "Eredita l'incertezza dei litri stimati; non è una ricevuta."),
        help("elapsed", "Tempo totale", "h:mm:ss", "Tempo tra campioni validi dell'accumulatore, incluse soste entro intervalli accettati.",
            "Durata complessiva misurata, soste comprese.", "Insieme alla distanza dà velocità media reale porta-a-porta.",
            "Intervalli oltre circa 15 s tra campioni non vengono conteggiati come guida continua.",
            "Se l'app era chiusa o disconnessa, quel tempo può mancare."),
        help("moving", "Tempo in movimento", "h:mm:ss", "Somma intervalli in cui la velocità supera circa 3 km/h.",
            "Tempo effettivamente in movimento, escluse soste lunghe.", "Aiuta a separare traffico/soste dal ritmo di marcia.",
            "Manovre lentissime sotto soglia possono non essere conteggiate come movimento.",
            "È una soglia pratica dell'app, non un dato ufficiale del veicolo."),
        help("average_speed", "Velocità media", "km/h", "Chilometri accumulati divisi per tempo totale, soste comprese.",
            "Velocità media complessiva dell'accumulatore.", "Spiega consumi e tempi meglio della velocità massima.",
            "In città è molto più bassa della velocità di crociera per semafori e soste.",
            "Dipende da distanza integrata e buchi di campionamento."),
        help("max_stops", "Velocità massima e soste", "km/h e numero", "Massimo PID 010D; sosta conteggiata dopo almeno 5 s sotto circa 1 km/h dopo movimento.",
            "Punta massima registrata e numero di fermate significative.", "Riassume percorso: autostrada, traffico e interruzioni.",
            "Brevi rallentamenti non sono soste; una sosta lunga conta una volta finché non riparti.",
            "La massima è il massimo campione OBD visto, non una misura certificata."),
        help("baseline", "Baseline consumo", "L/100 km", "Riferimento salvato/confrontabile scelto dall'app o dall'utente, con etichetta mostrata.",
            "Consumo medio di riferimento per confronti futuri.", "Permette di vedere se un viaggio consuma più o meno del riferimento.",
            "Ha senso solo con percorso, temperatura, carico e traffico simili.",
            "Una differenza dalla baseline è una variazione da spiegare, non una diagnosi."),
        help("previous_trip", "Viaggio precedente", "km e L/100 km", "Accumulatore viaggio conservato quando premi Reset viaggio.",
            "Distanza e consumo medio del viaggio precedente, con differenza dell'attuale.",
            "Confronto rapido andata/ritorno o stesso percorso in giorni diversi.",
            "Δ positivo significa attuale più assetato del precedente; Δ negativo più parsimonioso.",
            "Condizioni diverse possono spiegare tutto il Δ: non è prova di guasto o miglioramento meccanico."),
        help("maf", "MAF — massa aria aspirata", "g/s", "PID OBD 0166, canale MAF A dichiarato.",
            "Massa d'aria che entra nel motore ogni secondo.", "Controllo incrociato per potenza, EGR e carico; sale con giri e turbo.",
            "Minimo caldo nei log circa 3,3 g/s; sotto carico decine di g/s. Confronto valido solo a pari giri/carico/EGR.",
            "MAF basso/alto da solo non condanna sensore o turbo: EGR e condizioni cambiano il valore atteso."),
        help("fuel_gps", "Portata gasolio in massa", "g/s", "PID 019D oppure conversione da 015E con densità assunta 0,835 kg/L.",
            "Grammi di gasolio consumati ogni secondo.", "È l'ingresso principale del modello potenza e dei consumi integrati.",
            "Minimo indicativamente frazioni di g/s; forte carico diversi g/s.",
            "Dato centralina stimato: non è flussimetro esterno."),
        help("chart_panel", "Pannello grafico", "serie nel tempo", "Campioni sessione con asse orizzontale tempo; ogni serie normalizzata sulla propria scala dichiarata in legenda.",
            "Andamento nel tempo delle grandezze del pannello, per vedere relazioni e transitori.",
            "Tocca una legenda per spiegazione e statistiche della singola serie; interruzioni = dati mancanti.",
            "Finestre 30 s, 2 min, 10 min o sessione. Marker gialli evento, rossi rigenerazione.",
            "Serie con unità diverse sono normalizzate: altezze uguali non significano valori uguali. Leggi sempre legenda e scala."),
        help("chart_model", "Modello potenza e note grafico", "kW/CV stimati", "Portata gasolio, rendimento stimato, controllo MAF/AFR e dinamica veicolo; calibrazione utente se impostata.",
            "Come l'app ha stimato potenza, rendimento, AFR e potenza alle ruote in questo momento.",
            "Serve a capire confidenza e limiti prima di confrontare picchi o viaggi.",
            "Confidenza più alta quando carburante, aria e dinamica concordano; più bassa al minimo o con dati discordanti.",
            "Non è banco prova. Pendenza, vento, massa reale e rendimento trasmissione sono ipotesi."),
        help("settings", "Impostazioni e reset Consumi", "€/L, L, kg, fattore", "Valori inseriti da te: prezzo gasolio, capacità serbatoio, massa veicolo, calibrazione potenza e reset accumulatori.",
            "Parametri che cambiano costo, autonomia, potenza dinamica e azzeramenti.",
            "Impostali da fermo; reset viaggio conserva il precedente, reset rifornimento va fatto al pieno.",
            "Capacità e massa devono essere realistiche; calibrazione 1,00 significa nessuna correzione.",
            "Valori sbagliati qui rendono sbagliate le stime anche se i PID sono corretti."),
        help("accel_safety", "Sicurezza test accelerazione", "regola d'uso", "Avviso obbligatorio della scheda Accelerazioni, non un sensore.",
            "Ricorda che il test va fatto solo in area chiusa o legalmente idonea, con passeggero che gestisce il telefono.",
            "Serve a evitare interazioni del conducente in movimento e prove improvvisate nel traffico.",
            "Configura e arma da fermo o da passeggero; durante il test non servono tocchi, il report è automatico.",
            "Non usare la strada pubblica come pista. Se le condizioni cambiano, interrompi in sicurezza: nessun tempo vale un rischio."),
        help("accel_range", "Intervallo accelerazione", "km/h iniziale–finale", "Scelta utente a passi di 10 km/h: da fermo 0–30 fino a 0–200, oppure rolling come 40–100 e 60–120.",
            "Definisce velocità di partenza e traguardo del cronometro.",
            "Intervalli rolling riducono l'influenza della partenza e isolano ripresa, marce e potenza in un tratto preciso.",
            "0–100 è il confronto classico; 40–100 e 60–120 sono utili per ripresa. Valori solo multipli di 10.",
            "Confronta solo prove con stesso intervallo, sorgente, profilo, condizioni e carico: tempi OBD non sono tempi GPS certificati."),
        help("accel_time", "Tempo accelerazione", "secondi (s)", "Timestamp delle risposte velocità 010D, con attraversamenti iniziale/finale interpolati linearmente fra campioni.",
            "Tempo totale dall'inizio definito dall'app al raggiungimento della velocità finale.",
            "È il risultato principale e permette confronti ripetibili se frequenza e condizioni sono simili.",
            "Dipende da intervallo, marcia, temperatura, carico, pendenza, vento e aderenza; nessun valore universale è dichiarato.",
            "Velocità OBD quantizzata e latenza ELM introducono incertezza dichiarata nel report: non è cronometraggio GPS o da pista."),
        help("accel_split", "Split ogni 10 km/h", "s e m", "Attraversamenti interpolati di ogni soglia intermedia fra velocità iniziale e finale.",
            "Tempo cumulativo, tempo del tratto di 10 km/h e distanza stimata a ogni soglia.",
            "Mostra dove l'auto guadagna o perde: partenza, cambi marcia, calo di spinta o tratto finale.",
            "I tratti in marce basse sono normalmente più brevi; vicino al traguardo possono allungarsi. Confronto indicativo.",
            "Uno split anomalo da solo non diagnostica turbo, frizione o DPF: controlla marcia, pedale, MAP/boost e qualità campioni."),
        help("accel_distance", "Distanza del test", "metri (m)", "Integrazione trapezoidale della velocità OBD 010D nel tempo, dal via al traguardo interpolato.",
            "Distanza percorsa durante l'accelerazione misurata.",
            "Aiuta a capire quanto spazio serve per raggiungere la velocità e a confrontare prove simili.",
            "Cresce con tempo e velocità finale; pendenza e quantizzazione velocità influenzano la stima.",
            "È una distanza calcolata da OBD, non GPS: buchi o campioni lenti aumentano l'errore e vanno dichiarati."),
        help("accel_g", "Accelerazione media/massima", "m/s² e g", "Media da variazione velocità/tempo; massima da differenze velocità fra campioni con smoothing prudente.",
            "Quanto rapidamente aumenta la velocità; 1 g equivale a circa 9,81 m/s².",
            "La media riassume tutto il test, la massima descrive il picco di spinta dopo la partenza o in marcia bassa.",
            "Valori dipendono fortemente da marcia e velocità; picchi da un solo campione OBD sono filtrati e restano indicativi.",
            "Non è un accelerometro: pendenza, quantizzazione 1 km/h e latenza possono spostare il picco."),
        help("accel_quality", "Qualità campionamento", "Hz, ms, ±s", "Intervalli reali fra campioni velocità, latenza risposta 010D e periodo ciclo OBD registrati nel test.",
            "Frequenza effettiva, ritardo e incertezza temporale stimata del risultato.",
            "Core rapido è consigliato perché più campioni rendono split, cambi e curve più affidabili.",
            "Più Hz e minore latenza sono meglio; profili completi possono essere molto più lenti e allargare l'incertezza.",
            "Se la frequenza è bassa, il tempo resta una stima OBD: non confrontarlo al centesimo con prove GPS o Core rapido."),
        help("accel_curve_time_speed", "Grafico tempo–velocità", "s / km/h", "Campioni velocità 010D con timestamp; marker per split ogni 10 km/h e cambi marcia.",
            "Come cresce la velocità dal via al traguardo.",
            "La pendenza è l'accelerazione: tratti piatti possono coincidere con cambi, limitazioni o calo di spinta.",
            "Curva normalmente crescente e più ripida all'inizio; piccoli gradini derivano dalla quantizzazione OBD.",
            "Non interpolare mentalmente buchi lunghi: assenza di linea significa dato mancante, non velocità zero."),
        help("accel_curve_time_power", "Grafico tempo–potenza/coppia", "s / kW / Nm", "Potenza e coppia stimate dal modello Sky-D (gasolio, aria e dinamica), allineate ai campioni del test.",
            "Andamento nel tempo di potenza stimata e coppia stimata durante l'accelerazione.",
            "Collega cambi marcia e split alla spinta disponibile; picco e media sono nel report.",
            "La potenza sale con giri/carico e può cadere ai cambi; valori assoluti dipendono da calibrazione e condizioni.",
            "È una stima stradale, non banco prova: non usarla come potenza ufficiale o diagnosi motore."),
        help("accel_curve_rpm_speed", "Grafico giri–velocità", "rpm / km/h", "Regime 010C contro velocità 010D, con marker dei cambi marcia rilevati.",
            "Traiettoria giri/velocità durante il test e rapporti effettivamente usati.",
            "Ogni marcia forma una rampa; il salto verticale indica cambio e caduta giri.",
            "Marce basse: giri salgono rapidamente con poca velocità; marce alte: rampa più distesa. Andamento indicativo.",
            "Se la marcia è stimata e non letta da 01A4, marker e rampa vanno interpretati con cautela."),
        help("accel_curve_power_rpm", "Curva caratteristica potenza–giri", "rpm / kW / CV", "Potenza stimata in funzione del regime, con punti del test e inviluppo per fasce di giri.",
            "A quali giri il motore eroga la potenza stimata durante questa accelerazione.",
            "Mostra zona di spinta utile e se il picco arriva prima del cambio marcia.",
            "Nel diesel la potenza cresce fino a una zona alta poi può appiattirsi/calare; forma e picco sono indicativi.",
            "Non è una curva al banco: marcia, carico, temperature, DPF e modello di stima influenzano i punti."),
        help("accel_history", "Storico e miglior tempo", "s", "Report completati salvati localmente nell'app, separati per intervallo e sorgente OBD/SIM.",
            "Miglior tempo e prove precedenti per lo stesso intervallo.",
            "Permette confronti nel tempo dopo manutenzione o con condizioni simili, senza mescolare simulatore e auto reale.",
            "Il migliore è solo il minimo registrato: carico, pendenza, vento, temperatura e profilo possono spiegarlo.",
            "Non cancellare o confrontare prove con qualità molto diversa senza leggere frequenza, incertezza e condizioni.")

    ).associateBy { it.id }

    val sportIds: List<String> = listOf(
        "speed", "gear", "rpm", "coolant", "oil", "ratio", "power", "map", "boost",
        "rail", "pedal", "egt", "instant_consumption", "ecu_voltage", "adapter_voltage",
        "dpf_trigger", "dpf_pm", "dpf_distance"
    )
    val consumptionIds: List<String> = listOf(
        "instant_consumption", "flow", "fuel_level", "range",
        "session_scope", "trip_scope", "refuel_scope",
        "distance", "average_consumption", "litres", "cost", "elapsed", "moving",
        "average_speed", "max_stops", "power", "dpf_distance_count", "baseline",
        "previous_trip", "settings"
    )
    val chartSeriesIds: Map<String, String> = mapOf(
        "power_kw" to "power", "power_cv" to "power_cv", "wheel_kw" to "wheel_power",
        "torque_nm" to "torque", "speed_kmh" to "speed", "rpm" to "rpm",
        "pedal_pct" to "pedal", "gear" to "gear", "map_kpa" to "map",
        "boost_kpa" to "boost", "rail_bar" to "rail", "egt_c" to "egt",
        "maf_gps" to "maf", "fuel_gps" to "fuel_gps", "coolant_c" to "coolant",
        "oil_c" to "oil", "dpf_trigger_pct" to "dpf_trigger",
        "dpf_pm_g_l" to "dpf_pm", "dpf_distance_km" to "dpf_distance"
    )

    val accelerationIds: List<String> = listOf(
        "accel_safety", "accel_range", "accel_time", "accel_split", "accel_distance",
        "accel_g", "accel_quality", "accel_curve_time_speed", "accel_curve_time_power",
        "accel_curve_rpm_speed", "accel_curve_power_rpm", "accel_history",
        "speed", "rpm", "gear", "power", "torque", "map", "boost", "rail", "pedal",
        "maf", "egt", "coolant", "oil", "ecu_voltage", "adapter_voltage",
        "dpf_trigger", "dpf_pm", "dpf_distance"
    )

    fun require(id: String): IndicatorHelp =
        all[id] ?: error("Tooltip mancante per indicatore $id")

    fun request(id: String, currentValue: String, quality: String = "", extra: String = "") =
        IndicatorHelpRequest(require(id), currentValue, quality, extra)
}

/** Pure legend arithmetic: cells are equal columns, never a scrolling row. */
internal data class ChartLegendLayout(
    val columns: Int,
    val rows: Int,
    val cellWidthDp: Float,
    val legendHeightDp: Float,
    val fontFactor: Float,
    val compactStats: Boolean
) {
    fun fits(panelWidthDp: Float, panelHeightDp: Float, minChartHeightDp: Float = 54f): Boolean =
        columns >= 1 && cellWidthDp * columns <= panelWidthDp + 0.01f &&
            legendHeightDp + minChartHeightDp <= panelHeightDp + 0.01f
}

internal fun chartLegendLayout(
    panelWidthDp: Float,
    panelHeightDp: Float,
    seriesCount: Int,
    fontScale: Float = 1f
): ChartLegendLayout {
    val count = seriesCount.coerceAtLeast(1)
    val fontFactor = fullscreenFontFactor(fontScale)
    // Two columns on HONOR portrait and on each landscape panel; one only on
    // genuinely narrow panels. Large font keeps two columns but compacts text,
    // because one column would steal the chart height and invite overlap.
    val columns = when {
        panelWidthDp < 190f -> 1
        else -> minOf(2, count)
    }
    val rows = (count + columns - 1) / columns
    val gap = 4f
    val cellWidth = ((panelWidthDp - gap * (columns - 1)) / columns).coerceAtLeast(1f)
    val rowHeight = if (fontScale > 1.3f) 27f else 29f
    return ChartLegendLayout(
        columns = columns,
        rows = rows,
        cellWidthDp = cellWidth,
        legendHeightDp = rows * rowHeight + gap * (rows - 1).coerceAtLeast(0),
        fontFactor = fontFactor,
        compactStats = panelWidthDp < 300f || fontScale > 1.15f
    )
}

internal fun chartLegendStatsText(
    min: Double?, mean: Double?, max: Double?, digits: Int, compact: Boolean
): String {
    fun fmt(value: Double?): String = value?.let {
        if (digits == 0) "%.0f".format(java.util.Locale.ROOT, it)
        else "%.${digits}f".format(java.util.Locale.ROOT, it)
    } ?: "—"
    return if (compact) "↓${fmt(min)} μ${fmt(mean)} ↑${fmt(max)}"
    else "min ${fmt(min)} · media ${fmt(mean)} · max ${fmt(max)}"
}
