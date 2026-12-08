package com.plus.mualiy.larp.one.core.net

/** Cloudflare colo code → (city, ISO country). Advisory labels; ground truth is /cdn-cgi/trace. */
object ColoDb {
    data class Colo(val code: String, val city: String, val country: String) {
        val label: String get() = "$city ($country)"
    }

    val COLOS: Map<String, Colo> = listOf(
        Colo("AMS", "Amsterdam", "NL"), Colo("ARN", "Stockholm", "SE"), Colo("ATH", "Athens", "GR"),
        Colo("BCN", "Barcelona", "ES"), Colo("BEG", "Belgrade", "RS"), Colo("BGY", "Milan", "IT"),
        Colo("BHX", "Birmingham", "GB"), Colo("BRU", "Brussels", "BE"), Colo("BUD", "Budapest", "HU"),
        Colo("CPH", "Copenhagen", "DK"), Colo("DME", "Moscow", "RU"), Colo("DUB", "Dublin", "IE"),
        Colo("DUS", "Dusseldorf", "DE"), Colo("EIN", "Eindhoven", "NL"), Colo("FCO", "Rome", "IT"),
        Colo("FRA", "Frankfurt", "DE"), Colo("GDN", "Gdansk", "PL"), Colo("HEL", "Helsinki", "FI"),
        Colo("IST", "Istanbul", "TR"), Colo("KBP", "Kyiv", "UA"), Colo("KEF", "Reykjavik", "IS"),
        Colo("LCA", "Larnaca", "CY"), Colo("LHR", "London", "GB"), Colo("LIS", "Lisbon", "PT"),
        Colo("LJU", "Ljubljana", "SI"), Colo("LUX", "Luxembourg", "LU"), Colo("LYS", "Lyon", "FR"),
        Colo("MAD", "Madrid", "ES"), Colo("MAN", "Manchester", "GB"), Colo("MRS", "Marseille", "FR"),
        Colo("MUC", "Munich", "DE"), Colo("OSL", "Oslo", "NO"), Colo("OTP", "Bucharest", "RO"),
        Colo("PAR", "Paris", "FR"), Colo("PRG", "Prague", "CZ"), Colo("RIX", "Riga", "LV"),
        Colo("SOF", "Sofia", "BG"), Colo("TLL", "Tallinn", "EE"), Colo("VIE", "Vienna", "AT"),
        Colo("VNO", "Vilnius", "LT"), Colo("WAW", "Warsaw", "PL"), Colo("ZAG", "Zagreb", "HR"),
        Colo("ZRH", "Zurich", "CH"), Colo("TIA", "Tirana", "AL"),
        Colo("DXB", "Dubai", "AE"), Colo("AUH", "Abu Dhabi", "AE"), Colo("TLV", "Tel Aviv", "IL"),
        Colo("AMM", "Amman", "JO"), Colo("BEY", "Beirut", "LB"), Colo("DOH", "Doha", "QA"),
        Colo("KWI", "Kuwait", "KW"), Colo("RUH", "Riyadh", "SA"), Colo("JED", "Jeddah", "SA"),
        Colo("BAH", "Bahrain", "BH"), Colo("MCT", "Muscat", "OM"), Colo("IKA", "Tehran", "IR"),
        Colo("BGW", "Baghdad", "IQ"), Colo("TBS", "Tbilisi", "GE"), Colo("GYD", "Baku", "AZ"),
        Colo("TAS", "Tashkent", "UZ"), Colo("ALA", "Almaty", "KZ"),
        Colo("CAI", "Cairo", "EG"), Colo("JNB", "Johannesburg", "ZA"), Colo("CPT", "Cape Town", "ZA"),
        Colo("LOS", "Lagos", "NG"), Colo("NBO", "Nairobi", "KE"), Colo("ACC", "Accra", "GH"),
        Colo("CMN", "Casablanca", "MA"), Colo("TUN", "Tunis", "TN"), Colo("ALG", "Algiers", "DZ"),
        Colo("DEL", "Delhi", "IN"), Colo("BOM", "Mumbai", "IN"), Colo("MAA", "Chennai", "IN"),
        Colo("BLR", "Bengaluru", "IN"), Colo("HYD", "Hyderabad", "IN"), Colo("CCU", "Kolkata", "IN"),
        Colo("CMB", "Colombo", "LK"), Colo("DAC", "Dhaka", "BD"), Colo("KTM", "Kathmandu", "NP"),
        Colo("ISB", "Islamabad", "PK"), Colo("KHI", "Karachi", "PK"),
        Colo("SIN", "Singapore", "SG"), Colo("KUL", "Kuala Lumpur", "MY"), Colo("BKK", "Bangkok", "TH"),
        Colo("CGK", "Jakarta", "ID"), Colo("DPS", "Denpasar", "ID"), Colo("MNL", "Manila", "PH"),
        Colo("CEB", "Cebu", "PH"), Colo("HKG", "Hong Kong", "HK"), Colo("TPE", "Taipei", "TW"),
        Colo("KHH", "Kaohsiung", "TW"), Colo("NRT", "Tokyo", "JP"), Colo("KIX", "Osaka", "JP"),
        Colo("FUK", "Fukuoka", "JP"), Colo("ICN", "Seoul", "KR"), Colo("CJU", "Jeju", "KR"),
        Colo("PEK", "Beijing", "CN"), Colo("PVG", "Shanghai", "CN"), Colo("CAN", "Guangzhou", "CN"),
        Colo("SZX", "Shenzhen", "CN"), Colo("CTU", "Chengdu", "CN"), Colo("CKG", "Chongqing", "CN"),
        Colo("ULN", "Ulaanbaatar", "MN"), Colo("HAN", "Hanoi", "VN"), Colo("SGN", "Ho Chi Minh City", "VN"),
        Colo("SYD", "Sydney", "AU"), Colo("MEL", "Melbourne", "AU"), Colo("BNE", "Brisbane", "AU"),
        Colo("PER", "Perth", "AU"), Colo("ADL", "Adelaide", "AU"), Colo("AKL", "Auckland", "NZ"),
        Colo("CHC", "Christchurch", "NZ"),
        Colo("LAX", "Los Angeles", "US"), Colo("SJC", "San Jose", "US"), Colo("SEA", "Seattle", "US"),
        Colo("PDX", "Portland", "US"),
        Colo("DFW", "Dallas", "US"), Colo("IAH", "Houston", "US"), Colo("ORD", "Chicago", "US"),
        Colo("ATL", "Atlanta", "US"), Colo("MIA", "Miami", "US"), Colo("IAD", "Ashburn", "US"),
        Colo("EWR", "Newark", "US"), Colo("BOS", "Boston", "US"), Colo("PHL", "Philadelphia", "US"),
        Colo("DTW", "Detroit", "US"), Colo("MSP", "Minneapolis", "US"), Colo("CLT", "Charlotte", "US"),
        Colo("DEN", "Denver", "US"), Colo("PHX", "Phoenix", "US"), Colo("LAS", "Las Vegas", "US"),
        Colo("SLC", "Salt Lake City", "US"), Colo("HNL", "Honolulu", "US"), Colo("ANC", "Anchorage", "US"),
        Colo("YYZ", "Toronto", "CA"), Colo("YVR", "Vancouver", "CA"), Colo("YUL", "Montreal", "CA"),
        Colo("YYC", "Calgary", "CA"),
        Colo("MEX", "Mexico City", "MX"), Colo("GDL", "Guadalajara", "MX"), Colo("MTY", "Monterrey", "MX"),
        Colo("CUN", "Cancun", "MX"), Colo("PTY", "Panama City", "PA"), Colo("SJO", "San Jose", "CR"),
        Colo("SJU", "San Juan", "PR"),
        Colo("GRU", "Sao Paulo", "BR"), Colo("GIG", "Rio de Janeiro", "BR"), Colo("FOR", "Fortaleza", "BR"),
        Colo("EZE", "Buenos Aires", "AR"), Colo("SCL", "Santiago", "CL"), Colo("LIM", "Lima", "PE"),
        Colo("BOG", "Bogota", "CO"), Colo("UIO", "Quito", "EC"), Colo("MVD", "Montevideo", "UY"),
    ).associateBy { it.code }

    val COUNTRY_NAMES = mapOf(
        "AE" to "United Arab Emirates", "AR" to "Argentina", "AT" to "Austria", "AU" to "Australia",
        "AZ" to "Azerbaijan", "BE" to "Belgium", "BG" to "Bulgaria", "BH" to "Bahrain",
        "BR" to "Brazil", "CA" to "Canada", "CH" to "Switzerland", "CL" to "Chile",
        "CN" to "China", "CO" to "Colombia", "CR" to "Costa Rica", "CY" to "Cyprus",
        "CZ" to "Czechia", "DE" to "Germany", "DK" to "Denmark", "DZ" to "Algeria",
        "EC" to "Ecuador", "EE" to "Estonia", "EG" to "Egypt", "ES" to "Spain",
        "FI" to "Finland", "FR" to "France", "GB" to "United Kingdom", "GE" to "Georgia",
        "GH" to "Ghana", "GR" to "Greece", "HK" to "Hong Kong", "HR" to "Croatia",
        "HU" to "Hungary", "ID" to "Indonesia", "IE" to "Ireland", "IL" to "Israel",
        "IN" to "India", "IQ" to "Iraq", "IR" to "Iran", "IS" to "Iceland",
        "IT" to "Italy", "JO" to "Jordan", "JP" to "Japan", "KE" to "Kenya",
        "KG" to "Kyrgyzstan", "KR" to "South Korea", "KW" to "Kuwait", "KZ" to "Kazakhstan", "LB" to "Lebanon",
        "LK" to "Sri Lanka", "LT" to "Lithuania", "LU" to "Luxembourg", "LV" to "Latvia",
        "MA" to "Morocco", "MN" to "Mongolia", "MX" to "Mexico", "MY" to "Malaysia",
        "NG" to "Nigeria", "NL" to "Netherlands", "NO" to "Norway", "NP" to "Nepal",
        "NZ" to "New Zealand", "OM" to "Oman", "PA" to "Panama", "PE" to "Peru",
        "PH" to "Philippines", "PK" to "Pakistan", "PL" to "Poland", "PR" to "Puerto Rico",
        "PT" to "Portugal", "QA" to "Qatar", "RO" to "Romania", "RS" to "Serbia",
        "RU" to "Russia", "SA" to "Saudi Arabia", "SE" to "Sweden", "SG" to "Singapore",
        "SI" to "Slovenia", "TH" to "Thailand", "TN" to "Tunisia", "TR" to "Turkey",
        "TW" to "Taiwan", "UA" to "Ukraine", "US" to "United States", "UY" to "Uruguay",
        "UZ" to "Uzbekistan", "VN" to "Vietnam", "ZA" to "South Africa", "AL" to "Albania",
    )

    fun lookup(code: String?): Colo? = code?.let { COLOS[it.uppercase()] }

    fun countryName(code: String?): String = code?.let { COUNTRY_NAMES[it.uppercase()] } ?: "Unknown"

    /** Emoji flag from ISO-3166 alpha-2. */
    fun flag(countryCode: String?): String {
        if (countryCode == null || countryCode.length != 2) return "🌍"
        val cc = countryCode.uppercase()
        // Regional indicators live in the SMP: use Character.toChars for surrogates.
        return String(Character.toChars(0x1F1E6 + (cc[0] - 'A'))) +
            String(Character.toChars(0x1F1E6 + (cc[1] - 'A')))
    }

    /** Parse /cdn-cgi/trace body → (colo, loc, warp). */
    fun parseTrace(text: String): Triple<String?, String?, Boolean> {
        var colo: String? = null
        var loc: String? = null
        var warp = false
        for (line in text.lineSequence()) {
            val idx = line.indexOf('=')
            if (idx <= 0) continue
            when (line.substring(0, idx).trim()) {
                "colo" -> colo = line.substring(idx + 1).trim()
                "loc" -> loc = line.substring(idx + 1).trim()
                "warp" -> warp = line.substring(idx + 1).trim().equals("on", true)
            }
        }
        return Triple(colo, loc, warp)
    }
}
