"""Cloudflare colo resolution.

Two complementary mechanisms:

1. ``https://www.cloudflare.com/cdn-cgi/trace`` — when fetched *through* the
   WARP tunnel it reports ``colo=<CODE>``, ``loc=<CC>`` (the egress country!)
   and ``warp=on``.  This is the ground truth DeCast One's verify loop uses.
2. The colo-code → city/country table below, used to *label* endpoint scan
   results offline (a prefix that once landed in ``ARN`` is "Stockholm, SE").

Colo codes are IATA-like airport codes.  The table is intentionally tolerant:
unknown codes surface as ``??`` instead of failing.
"""

from __future__ import annotations

from dataclasses import dataclass

TRACE_URL = "https://www.cloudflare.com/cdn-cgi/trace"

# code -> (city, country_code)
COLOS: dict[str, tuple[str, str]] = {
    # --- Europe ---
    "AMS": ("Amsterdam", "NL"), "ARN": ("Stockholm", "SE"), "ATH": ("Athens", "GR"),
    "BCN": ("Barcelona", "ES"), "BEG": ("Belgrade", "RS"), "BGY": ("Milan", "IT"),
    "BHX": ("Birmingham", "GB"), "BRU": ("Brussels", "BE"), "BUD": ("Budapest", "HU"),
    "CPH": ("Copenhagen", "DK"), "DME": ("Moscow", "RU"), "DUB": ("Dublin", "IE"),
    "DUS": ("Dusseldorf", "DE"), "EIN": ("Eindhoven", "NL"), "FCO": ("Rome", "IT"),
    "FRA": ("Frankfurt", "DE"), "GDN": ("Gdansk", "PL"), "GOT": ("Gothenburg", "SE"),
    "HEL": ("Helsinki", "FI"), "IST": ("Istanbul", "TR"), "KBP": ("Kyiv", "UA"),
    "KEF": ("Reykjavik", "IS"), "KTW": ("Katowice", "PL"), "LCA": ("Larnaca", "CY"),
    "LHR": ("London", "GB"), "LIS": ("Lisbon", "PT"), "LJU": ("Ljubljana", "SI"),
    "LUX": ("Luxembourg", "LU"), "LYS": ("Lyon", "FR"), "MAD": ("Madrid", "ES"),
    "MAN": ("Manchester", "GB"), "MRS": ("Marseille", "FR"), "MSQ": ("Minsk", "BY"),
    "MUC": ("Munich", "DE"), "NCE": ("Nice", "FR"), "OSL": ("Oslo", "NO"),
    "OTP": ("Bucharest", "RO"), "PAR": ("Paris", "FR"), "PMO": ("Palermo", "IT"),
    "PRG": ("Prague", "CZ"), "RIX": ("Riga", "LV"), "SKG": ("Thessaloniki", "GR"),
    "SOF": ("Sofia", "BG"), "STR": ("Stuttgart", "DE"), "TIA": ("Tirana", "AL"),
    "TLL": ("Tallinn", "EE"), "TLS": ("Toulouse", "FR"), "TOS": ("Tromso", "NO"),
    "VIE": ("Vienna", "AT"), "VNO": ("Vilnius", "LT"), "WAW": ("Warsaw", "PL"),
    "ZAG": ("Zagreb", "HR"), "ZRH": ("Zurich", "CH"),
    # --- Middle East ---
    "AMM": ("Amman", "JO"), "AUH": ("Abu Dhabi", "AE"), "BAH": ("Bahrain", "BH"),
    "BEY": ("Beirut", "LB"), "BGW": ("Baghdad", "IQ"), "DOH": ("Doha", "QA"),
    "DXB": ("Dubai", "AE"), "GYD": ("Baku", "AZ"), "IKA": ("Tehran", "IR"),
    "ISB": ("Islamabad", "PK"), "JED": ("Jeddah", "SA"), "KHI": ("Karachi", "PK"),
    "KWI": ("Kuwait City", "KW"), "MCT": ("Muscat", "OM"), "RUH": ("Riyadh", "SA"),
    "TBS": ("Tbilisi", "GE"), "TLV": ("Tel Aviv", "IL"),
    # --- Africa ---
    "ACC": ("Accra", "GH"), "ALG": ("Algiers", "DZ"), "CAI": ("Cairo", "EG"),
    "CMN": ("Casablanca", "MA"), "CPT": ("Cape Town", "ZA"), "JNB": ("Johannesburg", "ZA"),
    "LOS": ("Lagos", "NG"), "NBO": ("Nairobi", "KE"), "TUN": ("Tunis", "TN"),
    # --- South & Central Asia ---
    "ALA": ("Almaty", "KZ"), "BLR": ("Bengaluru", "IN"), "BOM": ("Mumbai", "IN"),
    "CCU": ("Kolkata", "IN"), "CMB": ("Colombo", "LK"), "DAC": ("Dhaka", "BD"),
    "DEL": ("Delhi", "IN"), "FRU": ("Bishkek", "KG"), "HYD": ("Hyderabad", "IN"),
    "KTM": ("Kathmandu", "NP"), "MAA": ("Chennai", "IN"), "MLE": ("Male", "MV"),
    "TAS": ("Tashkent", "UZ"),
    # --- Asia-Pacific ---
    "AKL": ("Auckland", "NZ"), "BKK": ("Bangkok", "TH"), "BNE": ("Brisbane", "AU"),
    "CAN": ("Guangzhou", "CN"), "CEB": ("Cebu", "PH"), "CGK": ("Jakarta", "ID"),
    "CHC": ("Christchurch", "NZ"), "CJU": ("Jeju", "KR"), "CKG": ("Chongqing", "CN"),
    "CTU": ("Chengdu", "CN"), "DPS": ("Denpasar", "ID"), "FUK": ("Fukuoka", "JP"),
    "HAN": ("Hanoi", "VN"), "HGH": ("Hangzhou", "CN"), "HKG": ("Hong Kong", "HK"),
    "HKT": ("Phuket", "TH"), "ICN": ("Seoul", "KR"), "KHH": ("Kaohsiung", "TW"),
    "KIX": ("Osaka", "JP"), "KUL": ("Kuala Lumpur", "MY"), "MEL": ("Melbourne", "AU"),
    "MFM": ("Macau", "MO"), "MNL": ("Manila", "PH"), "NRT": ("Tokyo", "JP"),
    "PEK": ("Beijing", "CN"), "PER": ("Perth", "AU"), "PVG": ("Shanghai", "CN"),
    "RGN": ("Yangon", "MM"), "SGN": ("Ho Chi Minh City", "VN"), "SIN": ("Singapore", "SG"),
    "SZX": ("Shenzhen", "CN"), "SYD": ("Sydney", "AU"), "TPE": ("Taipei", "TW"),
    "TSN": ("Tianjin", "CN"), "ULN": ("Ulaanbaatar", "MN"), "VTE": ("Vientiane", "LA"),
    "XIY": ("Xi'an", "CN"),
    # --- North America ---
    "ANC": ("Anchorage", "US"), "ATL": ("Atlanta", "US"), "AUS": ("Austin", "US"),
    "BNA": ("Nashville", "US"), "BOS": ("Boston", "US"), "BWI": ("Baltimore", "US"),
    "CLE": ("Cleveland", "US"), "CLT": ("Charlotte", "US"), "CMH": ("Columbus", "US"),
    "DEN": ("Denver", "US"), "DFW": ("Dallas", "US"), "DTW": ("Detroit", "US"),
    "EWR": ("Newark", "US"), "HNL": ("Honolulu", "US"), "IAD": ("Ashburn", "US"),
    "IAH": ("Houston", "US"), "IND": ("Indianapolis", "US"), "JAX": ("Jacksonville", "US"),
    "LAS": ("Las Vegas", "US"), "LAX": ("Los Angeles", "US"), "MCI": ("Kansas City", "US"),
    "MCO": ("Orlando", "US"), "MEM": ("Memphis", "US"), "MIA": ("Miami", "US"),
    "MSP": ("Minneapolis", "US"), "MSY": ("New Orleans", "US"), "OKC": ("Oklahoma City", "US"),
    "OMA": ("Omaha", "US"), "ORD": ("Chicago", "US"), "PDX": ("Portland", "US"),
    "PHL": ("Philadelphia", "US"), "PHX": ("Phoenix", "US"), "PIT": ("Pittsburgh", "US"),
    "RDU": ("Raleigh", "US"), "SAN": ("San Diego", "US"), "SEA": ("Seattle", "US"),
    "SJC": ("San Jose", "US"), "SLC": ("Salt Lake City", "US"), "SMF": ("Sacramento", "US"),
    "STL": ("St. Louis", "US"), "TPA": ("Tampa", "US"), "YEG": ("Edmonton", "CA"),
    "YUL": ("Montreal", "CA"), "YOW": ("Ottawa", "CA"), "YVR": ("Vancouver", "CA"),
    "YYC": ("Calgary", "CA"), "YYZ": ("Toronto", "CA"),
    # --- Oceania ---
    "ADL": ("Adelaide", "AU"),
    # --- Latin America & Caribbean ---
    "ASU": ("Asuncion", "PY"), "BOG": ("Bogota", "CO"), "BSB": ("Brasilia", "BR"),
    "BUE": ("Buenos Aires", "AR"), "CCS": ("Caracas", "VE"), "CUN": ("Cancun", "MX"),
    "CWB": ("Curitiba", "BR"), "EZE": ("Buenos Aires", "AR"), "FOR": ("Fortaleza", "BR"),
    "GDL": ("Guadalajara", "MX"), "GIG": ("Rio de Janeiro", "BR"), "GRU": ("Sao Paulo", "BR"),
    "GUA": ("Guatemala City", "GT"), "GYE": ("Guayaquil", "EC"), "LIM": ("Lima", "PE"),
    "MAO": ("Manaus", "BR"), "MDE": ("Medellin", "CO"), "MEX": ("Mexico City", "MX"),
    "MVD": ("Montevideo", "UY"), "MTY": ("Monterrey", "MX"), "POA": ("Porto Alegre", "BR"),
    "PTY": ("Panama City", "PA"), "SCL": ("Santiago", "CL"), "SJO": ("San Jose", "CR"),
    "SJU": ("San Juan", "PR"), "SSA": ("Salvador", "BR"), "UIO": ("Quito", "EC"),
}

# Fast country-code → country-name (display only)
COUNTRY_NAMES: dict[str, str] = {
    "AE": "United Arab Emirates", "AR": "Argentina", "AT": "Austria", "AU": "Australia",
    "AZ": "Azerbaijan", "BD": "Bangladesh", "BE": "Belgium", "BG": "Bulgaria", "BH": "Bahrain",
    "BR": "Brazil", "BY": "Belarus", "CA": "Canada", "CH": "Switzerland",
    "CL": "Chile", "CN": "China", "CO": "Colombia", "CR": "Costa Rica",
    "CY": "Cyprus", "CZ": "Czechia", "DE": "Germany", "DK": "Denmark",
    "DO": "Dominican Republic", "DZ": "Algeria", "EC": "Ecuador", "EE": "Estonia",
    "EG": "Egypt",
    "ES": "Spain", "ET": "Ethiopia", "FI": "Finland", "FR": "France",
    "GB": "United Kingdom", "GE": "Georgia", "GH": "Ghana", "GR": "Greece",
    "GT": "Guatemala", "HK": "Hong Kong", "HR": "Croatia", "HU": "Hungary",
    "ID": "Indonesia", "IE": "Ireland", "IL": "Israel", "IN": "India",
    "IQ": "Iraq", "IR": "Iran", "IS": "Iceland", "IT": "Italy",
    "JO": "Jordan", "JP": "Japan", "KE": "Kenya", "KG": "Kyrgyzstan",
    "KR": "South Korea", "KW": "Kuwait", "KZ": "Kazakhstan", "LA": "Laos",
    "LB": "Lebanon",
    "LK": "Sri Lanka", "LT": "Lithuania", "LU": "Luxembourg", "LV": "Latvia",
    "MA": "Morocco", "MO": "Macau", "MN": "Mongolia", "MM": "Myanmar", "MX": "Mexico",
    "MY": "Malaysia", "MV": "Maldives", "NG": "Nigeria", "NL": "Netherlands",
    "NO": "Norway", "NP": "Nepal", "NZ": "New Zealand", "OM": "Oman",
    "PA": "Panama", "PE": "Peru", "PH": "Philippines", "PK": "Pakistan",
    "PL": "Poland", "PR": "Puerto Rico", "PT": "Portugal", "PY": "Paraguay",
    "QA": "Qatar", "RO": "Romania", "RS": "Serbia", "RU": "Russia",
    "SA": "Saudi Arabia", "SE": "Sweden", "SG": "Singapore", "SI": "Slovenia",
    "SK": "Slovakia", "TH": "Thailand", "TN": "Tunisia", "TR": "Turkey",
    "TW": "Taiwan", "UA": "Ukraine", "UG": "Uganda", "US": "United States",
    "UY": "Uruguay", "UZ": "Uzbekistan", "VE": "Venezuela", "VN": "Vietnam",
    "ZA": "South Africa", "AL": "Albania",
}


@dataclass(frozen=True)
class ColoInfo:
    code: str
    city: str
    country: str  # ISO-3166 alpha-2

    @property
    def label(self) -> str:
        return f"{self.city} ({self.country})"


def lookup_colo(code: str) -> ColoInfo:
    city, cc = COLOS.get(code.upper(), ("Unknown", "??"))
    return ColoInfo(code=code.upper(), city=city, country=cc)


@dataclass(frozen=True)
class TraceInfo:
    """Parsed ``/cdn-cgi/trace`` response."""

    colo: str | None
    loc: str | None  # egress country as seen by Cloudflare
    warp: bool
    ip: str | None
    raw: str

    @property
    def colo_info(self) -> ColoInfo | None:
        return lookup_colo(self.colo) if self.colo else None


def parse_trace(text: str) -> TraceInfo:
    fields: dict[str, str] = {}
    for line in text.splitlines():
        if "=" in line:
            k, _, v = line.partition("=")
            fields[k.strip()] = v.strip()
    warp = fields.get("warp", "").lower() == "on"
    return TraceInfo(
        colo=fields.get("colo"),
        loc=fields.get("loc"),
        warp=warp,
        ip=fields.get("ip"),
        raw=text,
    )


def colos_by_country() -> dict[str, list[ColoInfo]]:
    out: dict[str, list[ColoInfo]] = {}
    for code, (city, cc) in COLOS.items():
        out.setdefault(cc, []).append(ColoInfo(code=code, city=city, country=cc))
    for cc in out:
        out[cc].sort(key=lambda c: c.city)
    return out
