package com.nuvio.tv.livetv.news

/**
 * ZIP prefix (first three digits) -> the local market whose station carries that area. Only the
 * markets with a free live station are here; the prefixes are the ones their TV area covers.
 */
internal val ZIP3_MARKETS: Map<String, String> = buildMap {
    fun area(market: String, vararg prefixes: IntRange) =
        prefixes.forEach { r -> r.forEach { put(it.toString().padStart(3, '0'), market) } }

    area("Boston", 17..24)
    area("New York", 68..79, 87..89, 100..119)
    area("Philadelphia", 80..86, 180..181, 189..198)
    area("Pittsburgh", 150..154, 156..156, 160..160)
    area("Baltimore", 210..212, 214..214)
    area("Miami", 330..333)
    area("Detroit", 480..483)
    area("Minnesota", 550..551, 553..555, 560..560, 563..563)
    area("Chicago", 463..464, 600..608)
    area("Colorado", 800..809)
    area("Los Angeles", 900..908, 910..918, 923..928, 935..935)
    area("Bay Area", 940..941, 943..951, 954..954)
    area("Sacramento", 942..942, 952..953, 956..958)
}
