package com.proactivedevs.lessoner.domain.entry.search

data class EntrySearchCase(
    val text: String,
    val query: String,
    val matches: Boolean,
)

object EntrySearchCases {
    val ALL =
        listOf(
            EntrySearchCase("It is expected that the guys will come.", "expected", true),
            EntrySearchCase("The bridge was built in 1990.", "built", true),
            EntrySearchCase("Con «since» la acción sigue hasta hoy.", "since", true),
            EntrySearchCase("Preposiciones", "prepo", true),
            EntrySearchCase("Clase con Sarah", "sarah", true),
            EntrySearchCase("Gramática", "GRAMATICA", true),
            EntrySearchCase("Suena más natural con la pasiva", "mas natural", true),
            EntrySearchCase("Suena más natural con la pasiva", "pasívá", true),
            EntrySearchCase("I will receive it tomorrow.", "recieve", true),
            EntrySearchCase("I received it yesterday.", "recieve", true),
            EntrySearchCase("I met my friend yesterday.", "freind", true),
            EntrySearchCase("She explained the problem to me.", "explaned", true),
            EntrySearchCase("She explained the problem to me.", "exsplaind", true),
            EntrySearchCase("The guys are expected to come.", "expectd", true),
            EntrySearchCase("The guys are expected to come.", "expec", true),
            EntrySearchCase("The guys are expected to come.", "expectd to come", true),
            EntrySearchCase("The guys are expected to come.", "EXPECTED   TO", true),
            EntrySearchCase("The cat is black.", "cat", true),
            EntrySearchCase("Die Straße ist lang.", "strasse", true),
            EntrySearchCase("I don’t know.", "don't", true),
            EntrySearchCase("The cat is black.", "car", false),
            EntrySearchCase("I have a book.", "boko", false),
            EntrySearchCase("I have a book.", "bokk", false),
            EntrySearchCase("The guys are expected.", "exspectd", true),
            EntrySearchCase("The guys are expected.", "exspcted", true),
            EntrySearchCase("The guys are waiting.", "wiatign", false),
            EntrySearchCase("I will receive it tomorrow.", "reseeve", false),
            EntrySearchCase("You could do it.", "should", false),
            EntrySearchCase("Many people came.", "purple", false),
            EntrySearchCase("Use the phrasal form here.", "phrasal verb", false),
            EntrySearchCase("The verb is wrong.", "phrasal verb", false),
            EntrySearchCase("It is expected that the guys will come.", "phrasal verb", false),
            EntrySearchCase("I have 30 years.", "40 years", false),
        )
}
