package com.mazdaobdlab

data class PidInfo(val category: String, val name: String)

/** Descriptive Mode 01 catalog; no new decoding or diagnostic thresholds. */
object PidCatalog {
    val entries = mapOf(
        0x04 to PidInfo("Motore e coppia", "Carico calcolato"),
        0x0C to PidInfo("Motore e coppia", "Regime motore"),
        0x43 to PidInfo("Motore e coppia", "Carico assoluto"),
        0x49 to PidInfo("Motore e coppia", "Pedale D"),
        0x4A to PidInfo("Motore e coppia", "Pedale E"),
        0x61 to PidInfo("Motore e coppia", "Coppia richiesta"),
        0x62 to PidInfo("Motore e coppia", "Coppia effettiva stimata"),
        0x63 to PidInfo("Motore e coppia", "Coppia di riferimento"),
        0x0B to PidInfo("Turbo e aspirazione", "Pressione assoluta collettore MAP"),
        0x11 to PidInfo("Turbo e aspirazione", "Posizione farfalla"),
        0x33 to PidInfo("Turbo e aspirazione", "Pressione atmosferica"),
        0x45 to PidInfo("Turbo e aspirazione", "Posizione relativa farfalla"),
        0x4C to PidInfo("Turbo e aspirazione", "Comando farfalla"),
        0x66 to PidInfo("Turbo e aspirazione", "Sensori massa aria"),
        0x6C to PidInfo("Turbo e aspirazione", "Controllo farfalla"),
        0x6F to PidInfo("Turbo e aspirazione", "Pressione ingresso compressore"),
        0x70 to PidInfo("Turbo e aspirazione", "Controllo sovralimentazione"),
        0x71 to PidInfo("Turbo e aspirazione", "Controllo geometria variabile"),
        0x77 to PidInfo("Turbo e aspirazione", "Temperatura intercooler"),
        0x87 to PidInfo("Turbo e aspirazione", "Pressione assoluta collettore"),
        0x23 to PidInfo("Alimentazione", "Pressione rail"),
        0x2F to PidInfo("Alimentazione", "Livello carburante"),
        0x51 to PidInfo("Alimentazione", "Tipo carburante"),
        0x5D to PidInfo("Alimentazione", "Anticipo iniezione"),
        0x5E to PidInfo("Alimentazione", "Portata carburante"),
        0x6D to PidInfo("Alimentazione", "Controllo pressione carburante"),
        0x9D to PidInfo("Alimentazione", "Portata carburante motore"),
        0xA2 to PidInfo("Alimentazione", "Portata carburante cilindro"),
        0x3C to PidInfo("DPF, EGR ed emissioni", "Temperatura catalizzatore"),
        0x69 to PidInfo("DPF, EGR ed emissioni", "Controllo EGR"),
        0x6B to PidInfo("DPF, EGR ed emissioni", "Temperatura EGR"),
        0x73 to PidInfo("DPF, EGR ed emissioni", "Pressione scarico"),
        0x78 to PidInfo("DPF, EGR ed emissioni", "Temperature gas scarico"),
        0x7A to PidInfo("DPF, EGR ed emissioni", "Pressioni DPF"),
        0x83 to PidInfo("DPF, EGR ed emissioni", "Sensori NOx"),
        0x8B to PidInfo("DPF, EGR ed emissioni", "Post-trattamento diesel"),
        0x8C to PidInfo("DPF, EGR ed emissioni", "Sensori ossigeno a banda larga"),
        0xA1 to PidInfo("DPF, EGR ed emissioni", "Dati NOx corretti"),
        0x9E to PidInfo("DPF, EGR ed emissioni", "Portata gas scarico"),
        0x05 to PidInfo("Temperature", "Temperatura refrigerante"),
        0x0F to PidInfo("Temperature", "Temperatura aspirazione"),
        0x46 to PidInfo("Temperature", "Temperatura ambiente"),
        0x5C to PidInfo("Temperature", "Temperatura olio"),
        0x67 to PidInfo("Temperature", "Sensori refrigerante"),
        0x68 to PidInfo("Temperature", "Sensori temperatura aspirazione"),
        0x42 to PidInfo("Sistema elettrico", "Tensione ECU"),
        0x65 to PidInfo("Sistema elettrico", "Ingressi e uscite ausiliari"),
        0x0D to PidInfo("Viaggi e manutenzione", "Velocità veicolo"),
        0x1F to PidInfo("Viaggi e manutenzione", "Tempo motore acceso"),
        0x7F to PidInfo("Viaggi e manutenzione", "Tempo funzionamento esteso"),
        0x8E to PidInfo("Viaggi e manutenzione", "Coppia di attrito"),
        0xA4 to PidInfo("Viaggi e manutenzione", "Rapporto trasmissione"),
        0x01 to PidInfo("Diagnostica", "Monitor da cancellazione DTC"),
        0x02 to PidInfo("Diagnostica", "DTC freeze frame"),
        0x1C to PidInfo("Diagnostica", "Standard OBD"),
        0x21 to PidInfo("Diagnostica", "Distanza con MIL"),
        0x30 to PidInfo("Diagnostica", "Cicli riscaldamento"),
        0x31 to PidInfo("Diagnostica", "Distanza da cancellazione DTC"),
        0x41 to PidInfo("Diagnostica", "Monitor ciclo corrente"),
        0x4D to PidInfo("Diagnostica", "Tempo con MIL"),
        0x4E to PidInfo("Diagnostica", "Tempo da cancellazione DTC"),
        0x92 to PidInfo("Diagnostica", "Controllo sistema carburante")
    )
    const val ALL = "Tutti"
    const val UNKNOWN = "Non classificati"
    fun info(id: Int) = entries[id] ?: PidInfo(UNKNOWN, "PID non catalogato")
    fun categories(ids: Set<Int>) = listOf(ALL) + ids.map { info(it).category }.distinct().sorted()
    fun filter(ids: Set<Int>, category: String) = ids.filter { category == ALL || info(it).category == category }.sorted()
}
