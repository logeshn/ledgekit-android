package com.ledgekit.app.data

import androidx.annotation.DrawableRes
import com.ledgekit.app.R

data class CategoryPackIcon(
    val id: String,
    val label: String,
    val group: String,
    @DrawableRes val drawableRes: Int,
    val fallbackEmoji: String,
    val keywords: List<String>
)

/**
 * Built-in 500-icon illustrated 3D clay category pack stored via [CategoryEntity.iconKey]
 * using the `pack:<id>` prefix (zero Room schema migration required).
 *
 * Existing categories with normal emojis or Cashew icon names are automatically upgraded
 * visually to their closest matching 3D pack icon via [resolveIconForCategory].
 */
object CategoryIconPack {
    const val PACK_PREFIX = "pack:"

    private const val G_FOOD = "Food & Drinks"
    private const val G_HOME = "Home & Bills"
    private const val G_TRAVEL = "Vehicles & Travel"
    private const val G_HEALTH = "Health & Care"
    private const val G_SHOP = "Shopping & Fun"
    private const val G_FINANCE = "Finance & Work"
    private const val G_FAMILY = "Family & Culture"

    val PACK_GROUPS: List<String> = listOf(
        "All", G_FOOD, G_HOME, G_TRAVEL, G_HEALTH, G_SHOP, G_FINANCE, G_FAMILY
    )

    private fun ic(
        id: String,
        label: String,
        group: String,
        @DrawableRes res: Int,
        emoji: String,
        vararg kw: String
    ) = CategoryPackIcon(id, label, group, res, emoji, kw.toList())

    private val BASE_ICONS: List<CategoryPackIcon> = listOf(
        // Food & Drinks (44)
        ic("food", "Food", G_FOOD, R.drawable.ic_cat_food, "🍽️", "food", "dining", "dinner", "lunch", "breakfast", "meal", "restaurant", "swiggy", "zomato", "mess"),
        ic("biryani_pot", "Biryani", G_FOOD, R.drawable.ic_cat_biryani_pot, "🍲", "biryani", "briyani", "dum", "handi", "pulao", "kuska"),
        ic("dosa", "Dosa", G_FOOD, R.drawable.ic_cat_dosa, "🥞", "dosa", "chutney", "uttapam", "roast", "masala dosa"),
        ic("idli", "Idli", G_FOOD, R.drawable.ic_cat_idli, "🍚", "idli", "sambar", "pongal", "tiffin", "south indian", "vada"),
        ic("curd_rice", "Curd Rice", G_FOOD, R.drawable.ic_cat_curd_rice, "🥣", "curd rice", "variety rice", "lemon rice", "tamarind rice", "rice bowl"),
        ic("thali", "Meals / Thali", G_FOOD, R.drawable.ic_cat_thali, "🍛", "thali", "meals", "full meals", "curry", "dal", "roti", "chapati", "naan"),
        ic("parotta", "Parotta", G_FOOD, R.drawable.ic_cat_parotta, "🫓", "parotta", "paratha", "kothu", "salna", "barotta"),
        ic("egg", "Eggs", G_FOOD, R.drawable.ic_cat_egg, "🥚", "egg", "omelette", "boiled egg", "scrambled"),
        ic("cutlery", "Dining Out", G_FOOD, R.drawable.ic_cat_cutlery, "🍴", "dining out", "cutlery", "fork", "spoon", "buffet", "catering"),
        ic("takeaway_bag", "Takeaway", G_FOOD, R.drawable.ic_cat_takeaway_bag, "🥡", "takeaway", "take out", "parcel food", "food delivery", "pickup"),
        ic("snacks", "Snacks", G_FOOD, R.drawable.ic_cat_snacks, "🥟", "snack", "samosa", "quick bite", "street food", "puttu", "nei puttu", "vending", "karur snack", "kaalan"),
        ic("chaat", "Pani Puri", G_FOOD, R.drawable.ic_cat_chaat, "🥙", "pani puri", "paani poori", "chaat", "chat", "bhel", "masala puri", "pav bhaji"),
        ic("momos", "Momos", G_FOOD, R.drawable.ic_cat_momos, "🥟", "momo", "dumpling", "dimsum", "steamed"),
        ic("sandwich", "Sandwich", G_FOOD, R.drawable.ic_cat_sandwich, "🥪", "sandwich", "toast", "sub", "subway", "club"),
        ic("popcorn", "Popcorn", G_FOOD, R.drawable.ic_cat_popcorn, "🍿", "popcorn", "theatre snack", "caramel corn"),
        ic("chips", "Chips", G_FOOD, R.drawable.ic_cat_chips, "🍟", "chips", "lays", "crisps", "mixture", "murukku", "namkeen"),
        ic("salad", "Salad", G_FOOD, R.drawable.ic_cat_salad, "🥗", "salad", "healthy food", "diet", "greens", "bowl", "sprouts"),
        ic("burger", "Burger", G_FOOD, R.drawable.ic_cat_burger, "🍔", "burger", "fries", "fast food", "mcdonald", "wrap"),
        ic("pizza", "Pizza", G_FOOD, R.drawable.ic_cat_pizza, "🍕", "pizza", "domino", "italian", "pasta", "cheese"),
        ic("noodles", "Noodles", G_FOOD, R.drawable.ic_cat_noodles, "🍜", "noodle", "ramen", "chinese", "fried rice", "maggi", "asian"),
        ic("chicken", "Chicken", G_FOOD, R.drawable.ic_cat_chicken, "🍗", "chicken", "kfc", "fried chicken", "chicken 65", "non-veg", "non veg", "grill", "shawarma", "tandoori"),
        ic("meat_cut", "Meat / Mutton", G_FOOD, R.drawable.ic_cat_meat_cut, "🥩", "meat", "mutton", "steak", "butcher", "lamb", "beef"),
        ic("seafood", "Seafood", G_FOOD, R.drawable.ic_cat_seafood, "🦐", "fish", "prawn", "seafood", "crab", "shrimp", "squid"),
        ic("soup", "Soup", G_FOOD, R.drawable.ic_cat_soup, "🍲", "soup", "stew", "broth", "hot soup"),
        ic("coffee", "Tea & Coffee", G_FOOD, R.drawable.ic_cat_coffee, "☕", "tea", "chai", "coffee", "cafe", "samosa with tea"),
        ic("filter_coffee", "Filter Coffee", G_FOOD, R.drawable.ic_cat_filter_coffee, "☕", "filter coffee", "kaapi", "davara", "espresso", "latte", "cappuccino"),
        ic("coffee_beans", "Coffee Beans", G_FOOD, R.drawable.ic_cat_coffee_beans, "🫘", "coffee bean", "roast", "brew", "mocha"),
        ic("coconut_water", "Tender Coconut", G_FOOD, R.drawable.ic_cat_coconut_water, "🥥", "coconut", "elaneer", "tender coconut", "natural drink"),
        ic("juice", "Juice", G_FOOD, R.drawable.ic_cat_juice, "🥤", "juice", "rosemilk", "badam milk", "buttermilk", "lassi", "smoothie", "fresh juice"),
        ic("milkshake", "Milkshake", G_FOOD, R.drawable.ic_cat_milkshake, "🧋", "milkshake", "shake", "thickshake", "boba", "bubble tea", "cold coffee", "hot chocolate", "hot choclate"),
        ic("drinks", "Cool Drinks", G_FOOD, R.drawable.ic_cat_drinks, "🧃", "cool drink", "soda", "cola", "pepsi", "coke", "drinking water", "beverage", "sprite"),
        ic("cake", "Cake", G_FOOD, R.drawable.ic_cat_cake, "🍰", "cake", "pastry", "cupcake", "birthday cake"),
        ic("bakery", "Bakery", G_FOOD, R.drawable.ic_cat_bakery, "🥐", "bakery", "bun", "butter bun", "croissant", "biscuit"),
        ic("bread_loaf", "Bread", G_FOOD, R.drawable.ic_cat_bread_loaf, "🍞", "bread", "loaf", "rusk", "sourdough"),
        ic("donut", "Donut", G_FOOD, R.drawable.ic_cat_donut, "🍩", "donut", "doughnut", "waffle", "pancake"),
        ic("cookie", "Cookies", G_FOOD, R.drawable.ic_cat_cookie, "🍪", "cookie", "biscuits", "oreo", "cracker"),
        ic("sweets", "Sweets", G_FOOD, R.drawable.ic_cat_sweets, "🍮", "sweet", "mithai", "laddu", "barfi", "halwa", "gulab", "jalebi", "candy", "groundnut"),
        ic("chocolate", "Chocolate", G_FOOD, R.drawable.ic_cat_chocolate, "🍫", "chocolate", "brownie", "cocoa", "fudge", "truffle", "cadbury"),
        ic("kulfi", "Kulfi / Biz", G_FOOD, R.drawable.ic_cat_kulfi, "🍨", "kulfi", "popsicle", "business - kulfi", "kulfi business", "buying kulfi"),
        ic("ice_cream_cone", "Ice Cream", G_FOOD, R.drawable.ic_cat_ice_cream_cone, "🍦", "ice cream", "gelato", "sundae", "softy", "dessert", "cone"),
        ic("fruits", "Fruits", G_FOOD, R.drawable.ic_cat_fruits, "🍎", "fruit", "mango", "apple", "banana", "grape", "orange", "watermelon"),
        ic("vegetables", "Vegetables", G_FOOD, R.drawable.ic_cat_vegetables, "🥦", "vegetable", "veggie", "broccoli", "tomato", "onion", "greens", "organic"),
        ic("dry_fruits", "Dry Fruits", G_FOOD, R.drawable.ic_cat_dry_fruits, "🥜", "dry fruit", "almond", "cashew", "pistachio", "nuts", "raisin", "dates"),
        ic("honey_jar", "Honey & Jam", G_FOOD, R.drawable.ic_cat_honey_jar, "🍯", "honey", "jam", "peanut butter", "spread", "syrup"),

        ic("samosa", "Samosa", G_FOOD, R.drawable.ic_cat_samosa, "🥟", "samosa", "bajji", "tea snack"),
        ic("puffs", "Puffs", G_FOOD, R.drawable.ic_cat_puffs, "🥐", "puff", "puffs", "egg puff", "veg puff", "chicken puff", "bakery puff", "curry puff"),
        ic("bonda", "Bonda", G_FOOD, R.drawable.ic_cat_bonda, "🧆", "bonda", "mysore bonda", "aloo bonda", "potato bonda", "ulundu bonda", "bajji"),
        ic("pongal", "Pongal", G_FOOD, R.drawable.ic_cat_pongal, "🍚", "pongal", "ven pongal", "khichdi", "ghee pongal"),
        ic("vada", "Medu Vada", G_FOOD, R.drawable.ic_cat_vada, "🍩", "vada", "vadai", "medu vada", "ulundu", "ulundu vada", "sambar vada", "vada pav", "fritter"),
        ic("masala_vada", "Masala Vada", G_FOOD, R.drawable.ic_cat_masala_vada, "🧆", "masala vada", "paruppu vada", "paruppu vadai", "dal vada", "chana dal vada"),
        ic("upma", "Upma", G_FOOD, R.drawable.ic_cat_upma, "🥣", "upma", "rava", "semiya", "kichadi"),
        ic("chole_bhature", "Chole Bhature", G_FOOD, R.drawable.ic_cat_chole_bhature, "🍛", "chole", "bhature", "poori", "puri", "masala"),
        ic("paneer", "Paneer", G_FOOD, R.drawable.ic_cat_paneer, "🍲", "paneer", "butter masala", "kadai", "tikka", "north indian"),
        ic("fried_rice", "Fried Rice", G_FOOD, R.drawable.ic_cat_fried_rice, "🍚", "fried rice", "chinese", "manchurian", "schezwan"),
        ic("shawarma", "Shawarma / Roll", G_FOOD, R.drawable.ic_cat_shawarma, "🌯", "shawarma", "roll", "wrap", "kathi", "frankie", "burrito"),
        ic("falooda", "Falooda", G_FOOD, R.drawable.ic_cat_falooda, "🍨", "falooda", "jigarthanda", "sundae", "parfait", "rose milk"),
        ic("lassi", "Lassi / Buttermilk", G_FOOD, R.drawable.ic_cat_lassi, "🥛", "lassi", "buttermilk", "moru", "chaas", "curd drink"),
        ic("tea_kettle", "Tea Kettle", G_FOOD, R.drawable.ic_cat_tea_kettle, "🫖", "kettle", "chai", "green tea", "black tea", "herbal tea"),
        ic("soda_can", "Soft Drink", G_FOOD, R.drawable.ic_cat_soda_can, "🥤", "soda", "coke", "pepsi", "sprite", "fizz", "tin", "can"),
        ic("sugar_bag", "Sugar / Salt", G_FOOD, R.drawable.ic_cat_sugar_bag, "🧂", "sugar", "salt", "jaggery", "atta", "flour", "maida"),
        ic("pickles_jar", "Pickle / Jam", G_FOOD, R.drawable.ic_cat_pickles_jar, "🫙", "pickle", "oorugai", "jam", "sauce", "chutney jar", "condiment"),

        // Home & Bills (32)
        ic("groceries", "Groceries", G_HOME, R.drawable.ic_cat_groceries, "🛒", "grocer", "instamart", "blinkit", "zepto", "bigbasket", "dmart", "daily essential", "supermarket", "provisions", "kirana"),
        ic("rice_bag", "Rice & Grains", G_HOME, R.drawable.ic_cat_rice_bag, "🌾", "rice", "wheat", "atta", "flour", "grain", "dal bag", "ration"),
        ic("oil_bottle", "Cooking Oil", G_HOME, R.drawable.ic_cat_oil_bottle, "🫒", "oil", "cooking oil", "sunflower", "gingelly", "coconut oil", "olive"),
        ic("spices", "Spices", G_HOME, R.drawable.ic_cat_spices, "🌶️", "spice", "masala", "turmeric", "chili", "pepper", "cardamom", "salt"),
        ic("dairy", "Dairy & Milk", G_HOME, R.drawable.ic_cat_dairy, "🥛", "milk", "dairy", "curd", "butter", "ghee", "paneer", "cheese"),
        ic("rent", "Rent & Home", G_HOME, R.drawable.ic_cat_rent, "🏠", "rent", "house", "home", "flat", "apartment", "lease", "chennai house", "karur house", "karur home", "chennai home"),
        ic("keys", "Keys & Lock", G_HOME, R.drawable.ic_cat_keys, "🔑", "key", "lock", "duplicate key", "security deposit", "advance"),
        ic("household", "Furniture", G_HOME, R.drawable.ic_cat_household, "🛋️", "household", "furniture", "sofa", "chair", "table", "decor", "lamp"),
        ic("bed_mattress", "Bedroom", G_HOME, R.drawable.ic_cat_bed_mattress, "🛏️", "bed", "mattress", "pillow", "bedsheet", "blanket", "bedroom"),
        ic("curtains", "Curtains", G_HOME, R.drawable.ic_cat_curtains, "🪟", "curtain", "window", "blinds", "drape", "home decor"),
        ic("cookware", "Kitchen", G_HOME, R.drawable.ic_cat_cookware, "🍳", "kitchen", "cookware", "utensil", "vessel", "pressure cooker", "pan", "mixer"),
        ic("fridge", "Refrigerator", G_HOME, R.drawable.ic_cat_fridge, "🧊", "fridge", "refrigerator", "freezer", "cooler"),
        ic("ac", "AC & Cooling", G_HOME, R.drawable.ic_cat_ac, "❄️", "ac", "air conditioner", "ac service", "cooling"),
        ic("ceiling_fan", "Fan & Lights", G_HOME, R.drawable.ic_cat_ceiling_fan, "🌀", "fan", "ceiling fan", "exhaust", "ventilation"),
        ic("tv", "TV & DTH", G_HOME, R.drawable.ic_cat_tv, "📺", "tv", "sundirect", "dth", "cable", "tataplay", "dish", "television", "tv repair"),
        ic("laundry", "Laundry", G_HOME, R.drawable.ic_cat_laundry, "🧺", "laundry", "washing", "washing machine", "dry clean", "detergent"),
        ic("iron_box", "Ironing", G_HOME, R.drawable.ic_cat_iron_box, "♨️", "iron", "ironing", "press", "steam"),
        ic("cleaning", "Cleaning", G_HOME, R.drawable.ic_cat_cleaning, "🧹", "clean", "maid", "housekeeping", "mop", "broom", "vacuum"),
        ic("garbage_bin", "Waste & Bin", G_HOME, R.drawable.ic_cat_garbage_bin, "🗑️", "garbage", "trash", "waste", "dustbin", "recycle"),
        ic("bills", "Bills", G_HOME, R.drawable.ic_cat_bills, "⚡", "bill", "utilit", "interest", "tax & fine", "monthly", "due"),
        ic("electricity", "Electricity", G_HOME, R.drawable.ic_cat_electricity, "💡", "electric", "eb", "tneb", "power", "current", "bulb", "inverter"),
        ic("solar_panel", "Solar", G_HOME, R.drawable.ic_cat_solar_panel, "☀️", "solar", "panel", "renewable", "ups"),
        ic("water_drop", "Water Bill", G_HOME, R.drawable.ic_cat_water_drop, "💧", "water bill", "metro water", "tap", "purifier", "ro"),
        ic("water_can", "Water Can", G_HOME, R.drawable.ic_cat_water_can, "🚰", "water can", "bubble top", "20l", "tanker", "can water"),
        ic("gas_cylinder", "Gas Cylinder", G_HOME, R.drawable.ic_cat_gas_cylinder, "🔥", "gas", "cylinder", "lpg", "indane", "hp gas", "bharat gas", "stove"),
        ic("wifi", "Wi-Fi & Cloud", G_HOME, R.drawable.ic_cat_wifi, "📶", "wifi", "wi-fi", "broadband", "internet", "fiber", "cloud", "google cloud", "storage", "installation"),
        ic("mobile_recharge", "Recharge", G_HOME, R.drawable.ic_cat_mobile_recharge, "📱", "recharge", "mobile bill", "prepaid", "postpaid", "jio", "airtel", "vi", "sim", "data pack"),
        ic("security_cam", "Security / CCTV", G_HOME, R.drawable.ic_cat_security_cam, "📹", "cctv", "security", "alarm", "guard", "intercom", "camera security"),
        ic("tools", "Repair & Tools", G_HOME, R.drawable.ic_cat_tools, "🛠️", "repair", "maintenance", "hardware", "tool", "carpenter", "electrician"),
        ic("plumbing", "Plumbing", G_HOME, R.drawable.ic_cat_plumbing, "🔧", "plumb", "pipe", "leak", "bathroom", "faucet", "wrench"),
        ic("paint_roller", "Painting", G_HOME, R.drawable.ic_cat_paint_roller, "🖌️", "paint", "whitewash", "wall", "renovation"),
        ic("construction", "Construction", G_HOME, R.drawable.ic_cat_construction, "🏗️", "construction", "builder", "cement", "brick", "sand", "plot", "interior", "house build"),

        ic("ro_filter", "RO Purifier", G_HOME, R.drawable.ic_cat_ro_filter, "💧", "ro", "purifier", "water filter", "aquaguard", "kent"),
        ic("inverter_ups", "Inverter / UPS", G_HOME, R.drawable.ic_cat_inverter_ups, "🔋", "inverter", "ups", "backup", "power backup", "battery"),
        ic("microwave", "Microwave", G_HOME, R.drawable.ic_cat_microwave, "🍽️", "microwave", "oven", "otg", "air fryer", "toaster"),
        ic("mixer_grinder", "Mixer Grinder", G_HOME, R.drawable.ic_cat_mixer_grinder, "⚙️", "mixer", "mixie", "grinder", "blender", "juicer"),
        ic("gas_stove", "Gas Stove", G_HOME, R.drawable.ic_cat_gas_stove, "🔥", "stove", "hob", "burner", "induction", "chimney"),
        ic("geyser", "Geyser", G_HOME, R.drawable.ic_cat_geyser, "🚿", "geyser", "water heater", "boiler", "hot water"),
        ic("door_lock", "Door Lock", G_HOME, R.drawable.ic_cat_door_lock, "🔐", "lock", "smart lock", "keyless", "latch", "gate lock"),
        ic("sofa", "Sofa", G_HOME, R.drawable.ic_cat_sofa, "🛋️", "sofa", "couch", "recliner", "living room", "cushion"),
        ic("dining_table", "Dining Table", G_HOME, R.drawable.ic_cat_dining_table, "🪑", "dining table", "table", "chair", "furniture"),
        ic("wardrobe", "Wardrobe", G_HOME, R.drawable.ic_cat_wardrobe, "🚪", "wardrobe", "cupboard", "almirah", "closet", "shelf"),
        ic("lamp_light", "Lamp / Lighting", G_HOME, R.drawable.ic_cat_lamp_light, "💡", "lamp", "bulb", "led", "tube light", "lighting"),
        ic("broom_mop", "Broom / Mop", G_HOME, R.drawable.ic_cat_broom_mop, "🧹", "broom", "mop", "wiper", "sweep", "maid", "househelp"),
        ic("detergent", "Detergent", G_HOME, R.drawable.ic_cat_detergent, "🧴", "detergent", "surf", "ariel", "tide", "fabric", "softener"),
        ic("pest_control", "Pest Control", G_HOME, R.drawable.ic_cat_pest_control, "🧴", "pest", "mosquito", "repellent", "spray", "fumigation"),

        // Vehicles & Travel (32)
        ic("fuel", "Fuel", G_TRAVEL, R.drawable.ic_cat_fuel, "⛽", "fuel", "petrol", "diesel", "petrol - chennai", "petrol - karur", "petrol - others", "vehicle"),
        ic("ev_charging", "EV Charging", G_TRAVEL, R.drawable.ic_cat_ev_charging, "🔌", "ev", "charging", "electric vehicle", "ather", "ola electric", "charger station"),
        ic("bike", "Bike", G_TRAVEL, R.drawable.ic_cat_bike, "🏍️", "bike", "scooter", "two wheeler", "motorcycle", "bike service", "bike accessor"),
        ic("helmet", "Helmet & Gear", G_TRAVEL, R.drawable.ic_cat_helmet, "🪖", "helmet", "riding", "glove", "jacket", "bike gear"),
        ic("bicycle", "Cycle", G_TRAVEL, R.drawable.ic_cat_bicycle, "🚲", "cycle", "bicycle", "cycling"),
        ic("car", "Car", G_TRAVEL, R.drawable.ic_cat_car, "🚗", "car", "four wheeler", "sedan", "suv", "driving", "car service"),
        ic("car_wash", "Waterwash", G_TRAVEL, R.drawable.ic_cat_car_wash, "🧽", "waterwash", "car wash", "bike wash", "wash", "detailing", "polish"),
        ic("tyre_battery", "Tyre & Battery", G_TRAVEL, R.drawable.ic_cat_tyre_battery, "🔋", "tyre", "tire", "battery", "puncture", "wheel", "alignment", "spare"),
        ic("mechanic", "Mechanic / Oil", G_TRAVEL, R.drawable.ic_cat_mechanic, "🛢️", "mechanic", "engine oil", "service center", "oil change", "lubricant"),
        ic("parking", "Parking", G_TRAVEL, R.drawable.ic_cat_parking, "🅿️", "parking", "car parking", "bike parking", "valet", "garage"),
        ic("toll_gate", "Toll / FASTag", G_TRAVEL, R.drawable.ic_cat_toll_gate, "🚧", "toll", "fastag", "highway", "nhai"),
        ic("transport", "Train & Auto", G_TRAVEL, R.drawable.ic_cat_transport, "🚆", "transport", "train", "local - train", "irctc", "commute"),
        ic("auto_rickshaw", "Auto", G_TRAVEL, R.drawable.ic_cat_auto_rickshaw, "🛺", "auto", "share auto", "rapido", "rickshaw", "auto & cab"),
        ic("metro", "Metro / CMRL", G_TRAVEL, R.drawable.ic_cat_metro, "🚇", "metro", "cmrl", "metro - chennai", "smart card", "subway", "transit card"),
        ic("bus", "Bus", G_TRAVEL, R.drawable.ic_cat_bus, "🚌", "bus", "omni bus", "govt bus", "mtc", "redbus", "volvo", "sleeper"),
        ic("taxi", "Cab & Taxi", G_TRAVEL, R.drawable.ic_cat_taxi, "🚕", "taxi", "cab", "uber", "ola", "airport cab"),
        ic("flight", "Flight", G_TRAVEL, R.drawable.ic_cat_flight, "✈️", "flight", "airline", "indigo", "airport", "air", "boarding"),
        ic("boat", "Boat & Ferry", G_TRAVEL, R.drawable.ic_cat_boat, "⛵", "boat", "ferry", "cruise", "ship", "boating"),
        ic("travel", "Travel & Trip", G_TRAVEL, R.drawable.ic_cat_travel, "🧳", "travel", "trip", "tour", "vacation", "holiday", "luggage", "baggage"),
        ic("road_map", "Map & Route", G_TRAVEL, R.drawable.ic_cat_road_map, "🗺️", "map", "route", "road trip", "navigation", "guide"),
        ic("passport", "Passport / Visa", G_TRAVEL, R.drawable.ic_cat_passport, "🛂", "passport", "visa", "immigration", "international", "forex"),
        ic("camping", "Camping", G_TRAVEL, R.drawable.ic_cat_camping, "⛺", "camp", "tent", "bonfire", "outdoors", "hike"),
        ic("hills", "Hill Station", G_TRAVEL, R.drawable.ic_cat_hills, "🏞️", "ooty", "coorg", "kodaikanal", "munnar", "tada", "hills", "trek", "mountain", "nature"),
        ic("beach", "Beach", G_TRAVEL, R.drawable.ic_cat_beach, "🏖️", "beach", "pondy", "pondicherry", "goa", "resort", "coast", "sea"),
        ic("hotel", "Hotel", G_TRAVEL, R.drawable.ic_cat_hotel, "🏨", "hotel", "stay", "lodge", "room", "oyo", "airbnb", "hostel", "pg"),
        ic("tickets", "Tickets", G_TRAVEL, R.drawable.ic_cat_tickets, "🎟️", "ticket", "tourist", "entry", "pass", "zoo", "museum", "park", "show"),
        ic("train", "Train / IRCTC", G_TRAVEL, R.drawable.ic_cat_train, "🚆", "train", "irctc", "railway", "rail", "express", "vande bharat"),
        ic("luggage", "Luggage", G_TRAVEL, R.drawable.ic_cat_luggage, "🧳", "luggage", "suitcase", "baggage", "trolley", "packing"),
        ic("compass", "Navigation", G_TRAVEL, R.drawable.ic_cat_compass, "🧭", "compass", "navigation", "trip", "tour", "explore", "guide"),
        ic("tent_mountain", "Trekking", G_TRAVEL, R.drawable.ic_cat_tent_mountain, "⛰️", "trek", "hiking", "mountain", "adventure", "camp", "trail"),
        ic("fuel_can", "Engine Oil", G_TRAVEL, R.drawable.ic_cat_fuel_can, "🛢️", "engine oil", "lubricant", "coolant", "jerrycan", "spare fuel", "oil change"),
        ic("parking_ticket", "Traffic Fine", G_TRAVEL, R.drawable.ic_cat_parking_ticket, "⚠️", "fine", "challan", "penalty", "traffic fine", "violation", "ticket fine"),

        ic("scooter_ev", "EV Scooter", G_TRAVEL, R.drawable.ic_cat_scooter_ev, "🛵", "scooter", "scooty", "activa", "ather", "ola electric", "ev bike"),
        ic("suv_car", "SUV / Car", G_TRAVEL, R.drawable.ic_cat_suv_car, "🚙", "suv", "jeep", "innova", "ertiga", "sedan", "hatchback"),
        ic("truck_cargo", "Mini Truck", G_TRAVEL, R.drawable.ic_cat_truck_cargo, "🚚", "truck", "tempo", "porter", "shifting", "cargo", "mover"),
        ic("ferry_ship", "Ferry / Cruise", G_TRAVEL, R.drawable.ic_cat_ferry_ship, "⛴️", "ferry", "cruise", "ship", "steamer", "harbour"),
        ic("cable_car", "Ropeway / Cable", G_TRAVEL, R.drawable.ic_cat_cable_car, "🚡", "cable car", "ropeway", "gondola", "hill ride"),
        ic("boarding_pass", "Boarding Pass", G_TRAVEL, R.drawable.ic_cat_boarding_pass, "🎫", "boarding", "airfare", "indigo", "air india", "airline"),
        ic("hotel_key", "Hotel Key", G_TRAVEL, R.drawable.ic_cat_hotel_key, "🔑", "hotel key", "resort", "check in", "suite", "villa"),
        ic("fuel_pump", "Petrol Pump", G_TRAVEL, R.drawable.ic_cat_fuel_pump, "⛽", "petrol pump", "diesel", "hp", "indian oil", "bharat petroleum"),
        ic("brake_disc", "Brake / Service", G_TRAVEL, R.drawable.ic_cat_brake_disc, "🛞", "brake", "clutch", "chain", "alignment", "spare part"),
        ic("car_insurance", "Car Insurance", G_TRAVEL, R.drawable.ic_cat_car_insurance, "🛡️", "car insurance", "bike insurance", "vehicle policy", "third party"),
        ic("dashcam", "Dashcam", G_TRAVEL, R.drawable.ic_cat_dashcam, "📹", "dashcam", "car camera", "gps tracker", "accessory"),
        ic("gps_pin", "Location / Map", G_TRAVEL, R.drawable.ic_cat_gps_pin, "📍", "map", "route", "location", "destination", "gps"),
        ic("bus_pass", "Bus Pass", G_TRAVEL, R.drawable.ic_cat_bus_pass, "🪪", "bus pass", "season pass", "commute pass", "metro card"),
        ic("toll_fastag", "FASTag", G_TRAVEL, R.drawable.ic_cat_toll_fastag, "🏷️", "fastag", "nhai", "toll tag", "highway"),

        // Health & Care (32)
        ic("medical", "Medical", G_HEALTH, R.drawable.ic_cat_medical, "🏥", "medical", "hospital", "doctor", "clinic", "checkup", "lab", "scan", "health", "consultation"),
        ic("ambulance", "Emergency", G_HEALTH, R.drawable.ic_cat_ambulance, "🚑", "ambulance", "emergency", "icu", "urgent"),
        ic("medicine", "Medicine", G_HEALTH, R.drawable.ic_cat_medicine, "💊", "medicine", "pharmacy", "tablet", "pill", "vitamin", "syrup"),
        ic("syringe", "Vaccine / PRP", G_HEALTH, R.drawable.ic_cat_syringe, "💉", "vaccine", "injection", "prp", "syringe", "blood test", "immuniz"),
        ic("thermometer", "Clinic Care", G_HEALTH, R.drawable.ic_cat_thermometer, "🌡️", "fever", "thermometer", "first aid", "bandage", "clinic care"),
        ic("hair_care", "Hair Care", G_HEALTH, R.drawable.ic_cat_hair_care, "🧴", "hair", "psg", "minoxidil", "shampoo", "serum", "hair treatment", "hair medicine", "dermat"),
        ic("eye_care", "Eye Care", G_HEALTH, R.drawable.ic_cat_eye_care, "👓", "eye", "eye hospital", "optical", "glasses", "lens", "vision", "specs"),
        ic("dental", "Dental", G_HEALTH, R.drawable.ic_cat_dental, "🦷", "dental", "dentist", "tooth", "teeth", "braces"),
        ic("personal_care", "Salon & Care", G_HEALTH, R.drawable.ic_cat_personal_care, "💈", "personal care", "haircut", "salon", "barber", "self care", "groom"),
        ic("spa", "Spa & Massage", G_HEALTH, R.drawable.ic_cat_spa, "💆‍♂️", "spa", "massage", "massage chair", "relax", "wellness", "therapy"),
        ic("yoga", "Yoga", G_HEALTH, R.drawable.ic_cat_yoga, "🧘", "yoga", "meditation", "mindful", "pilates"),
        ic("fitness", "Gym & Fitness", G_HEALTH, R.drawable.ic_cat_fitness, "🏋️", "gym", "fitness", "workout", "protein", "dumbbell"),
        ic("makeup", "Beauty", G_HEALTH, R.drawable.ic_cat_makeup, "💄", "beauty", "makeup", "cosmetic", "lipstick", "skincare", "parlour"),
        ic("perfume", "Perfume", G_HEALTH, R.drawable.ic_cat_perfume, "🧴", "perfume", "fragrance", "deodorant", "cologne", "scent"),
        ic("stethoscope", "Doctor Visit", G_HEALTH, R.drawable.ic_cat_stethoscope, "🩺", "doctor", "checkup", "consultation", "clinic", "physician", "op"),
        ic("hospital", "Hospital", G_HEALTH, R.drawable.ic_cat_hospital, "🏥", "hospital", "emergency", "admission", "surgery", "ward", "nursing"),
        ic("xray", "Lab / Scan", G_HEALTH, R.drawable.ic_cat_xray, "🩻", "xray", "x-ray", "scan", "mri", "ct", "lab", "blood test", "diagnostic", "pathology"),
        ic("bandaid", "First Aid", G_HEALTH, R.drawable.ic_cat_bandaid, "🩹", "bandaid", "bandage", "first aid", "wound", "dressing", "ointment"),
        ic("wheelchair", "Rehab / Care", G_HEALTH, R.drawable.ic_cat_wheelchair, "♿", "wheelchair", "rehab", "physio", "physiotherapy", "mobility", "elder care"),
        ic("vitamins", "Vitamins", G_HEALTH, R.drawable.ic_cat_vitamins, "💊", "vitamin", "supplement", "protein", "whey", "multivitamin", "calcium", "iron"),
        ic("brain", "Mental Health", G_HEALTH, R.drawable.ic_cat_brain, "🧠", "mental health", "therapy", "counseling", "mind", "stress", "meditation"),
        ic("heart_pulse", "Heart / Cardio", G_HEALTH, R.drawable.ic_cat_heart_pulse, "❤️", "heart", "cardio", "ecg", "bp", "blood pressure", "pulse"),
        ic("pregnant", "Maternity", G_HEALTH, R.drawable.ic_cat_pregnant, "🤰", "maternity", "pregnancy", "gynec", "prenatal", "baby scan"),
        ic("skin_cream", "Skincare", G_HEALTH, R.drawable.ic_cat_skin_cream, "🧴", "skincare", "moisturizer", "sunscreen", "cream", "serum", "lotion", "derma"),
        ic("toothbrush", "Oral Care", G_HEALTH, R.drawable.ic_cat_toothbrush, "🪥", "toothbrush", "toothpaste", "mouthwash", "oral", "floss"),
        ic("soap_bottle", "Bath / Hygiene", G_HEALTH, R.drawable.ic_cat_soap_bottle, "🧼", "soap", "shampoo", "body wash", "handwash", "hygiene", "sanitary"),
        ic("barbell", "Gym Weights", G_HEALTH, R.drawable.ic_cat_barbell, "🏋️", "gym", "barbell", "dumbbell", "weights", "workout", "strength"),
        ic("treadmill", "Cardio Machine", G_HEALTH, R.drawable.ic_cat_treadmill, "🏃", "treadmill", "cardio", "fitness club", "exercise", "trainer"),
        ic("water_bottle", "Hydration", G_HEALTH, R.drawable.ic_cat_water_bottle, "🥤", "water bottle", "hydration", "flask", "electrolyte", "ors"),
        ic("sleep_mask", "Sleep / Rest", G_HEALTH, R.drawable.ic_cat_sleep_mask, "😴", "sleep", "rest", "mask", "pillow", "insomnia"),
        ic("scale_weight", "Weight Scale", G_HEALTH, R.drawable.ic_cat_scale_weight, "⚖️", "weight", "scale", "bmi", "diet", "nutrition"),
        ic("salon_chair", "Salon / Cut", G_HEALTH, R.drawable.ic_cat_salon_chair, "💈", "salon", "barber", "haircut", "grooming", "parlour", "beard", "trim"),

        ic("blood_drop", "Blood Test", G_HEALTH, R.drawable.ic_cat_blood_drop, "🩸", "blood", "cbc", "sugar test", "thyroid", "donation"),
        ic("iv_drip", "IV / Drip", G_HEALTH, R.drawable.ic_cat_iv_drip, "💉", "drip", "saline", "infusion", "inpatient", "ward"),
        ic("glasses_rx", "Eyeglasses", G_HEALTH, R.drawable.ic_cat_glasses_rx, "👓", "glasses", "spectacles", "lenskart", "frame", "optics", "lens"),
        ic("hearing_aid", "Hearing Care", G_HEALTH, R.drawable.ic_cat_hearing_aid, "🦻", "hearing", "ent", "ear", "audiology"),
        ic("crutches", "Ortho / Crutches", G_HEALTH, R.drawable.ic_cat_crutches, "🩼", "ortho", "fracture", "crutches", "knee", "bone", "physio"),
        ic("mask_n95", "Face Mask", G_HEALTH, R.drawable.ic_cat_mask_n95, "😷", "mask", "n95", "sanitizer", "covid", "protection"),
        ic("ice_pack", "Ice Pack", G_HEALTH, R.drawable.ic_cat_ice_pack, "🧊", "ice pack", "hot bag", "pain relief", "compress"),
        ic("protein_scoop", "Protein Powder", G_HEALTH, R.drawable.ic_cat_protein_scoop, "🥤", "protein", "creatine", "bcaa", "mass gainer", "nutrition"),
        ic("meditation_lotus", "Meditation", G_HEALTH, R.drawable.ic_cat_meditation_lotus, "🧘", "meditation", "mindfulness", "zen", "pranayama", "breathing"),
        ic("nail_polish", "Nail Care", G_HEALTH, R.drawable.ic_cat_nail_polish, "💅", "nail", "manicure", "pedicure", "polish"),
        ic("razor", "Shaving / Razor", G_HEALTH, R.drawable.ic_cat_razor, "🪒", "razor", "shave", "blade", "trimmer", "foam"),
        ic("hair_dryer", "Hair Dryer", G_HEALTH, R.drawable.ic_cat_hair_dryer, "💇", "hair dryer", "straightener", "styling", "blowdry"),
        ic("sunscreen", "Sunscreen", G_HEALTH, R.drawable.ic_cat_sunscreen, "🧴", "sunscreen", "spf", "uv", "tan"),
        ic("body_lotion", "Body Lotion", G_HEALTH, R.drawable.ic_cat_body_lotion, "🧴", "lotion", "aloe", "vaseline", "body cream", "moisturize"),

        // Shopping & Fun (30)
        ic("shopping", "Shopping", G_SHOP, R.drawable.ic_cat_shopping, "🛍️", "shopping", "amazon", "flipkart", "myntra", "mall", "store", "online"),
        ic("percent_offer", "Offers / Deals", G_SHOP, R.drawable.ic_cat_percent_offer, "🏷️", "offer", "discount", "sale", "deal", "coupon", "cashback deal"),
        ic("clothing", "Dress", G_SHOP, R.drawable.ic_cat_clothing, "👕", "dress", "cloth", "shirt", "pant", "jeans", "fashion", "apparel", "gift dress"),
        ic("sewing", "Tailoring", G_SHOP, R.drawable.ic_cat_sewing, "🧵", "tailor", "sewing", "stitch", "alteration", "fabric", "craft"),
        ic("footwear", "Footwear", G_SHOP, R.drawable.ic_cat_footwear, "👟", "shoe", "slipper", "sandal", "footwear", "sneaker", "crocs"),
        ic("running", "Sports Shoes", G_SHOP, R.drawable.ic_cat_running, "🏃", "running", "marathon", "jogging", "track", "athletic"),
        ic("backpack", "Bags", G_SHOP, R.drawable.ic_cat_backpack, "🎒", "bag", "backpack", "purse", "luggage bag", "handbag"),
        ic("watch", "Watch", G_SHOP, R.drawable.ic_cat_watch, "⌚", "watch", "smartwatch", "samsung watch", "watch battery", "strap", "accessor"),
        ic("sunglasses", "Sunglasses", G_SHOP, R.drawable.ic_cat_sunglasses, "🕶️", "sunglass", "shades", "goggles"),
        ic("jewelry", "Jewelry", G_SHOP, R.drawable.ic_cat_jewelry, "💍", "jewelry", "jewel", "ring", "chain", "necklace", "diamond", "silver"),
        ic("smartphone", "Smartphone", G_SHOP, R.drawable.ic_cat_smartphone, "📱", "phone", "smartphone", "iphone", "android", "mobile repair", "screen guard"),
        ic("tablet", "Tablet", G_SHOP, R.drawable.ic_cat_tablet, "📲", "tablet", "ipad", "stylus", "e-reader"),
        ic("electronics", "Laptop & Tech", G_SHOP, R.drawable.ic_cat_electronics, "💻", "electronic", "laptop", "laptop repair", "gadget", "tech", "hardware"),
        ic("monitor", "PC & Monitor", G_SHOP, R.drawable.ic_cat_monitor, "🖥️", "monitor", "desktop", "keyboard", "mouse", "pc", "desk", "setup"),
        ic("earbuds", "Earbuds", G_SHOP, R.drawable.ic_cat_earbuds, "🎧", "earbud", "airpods", "tws", "earphone", "bluetooth"),
        ic("powerbank", "Chargers", G_SHOP, R.drawable.ic_cat_powerbank, "🔋", "power bank", "powerbank", "charger", "adapter", "cable", "usb"),
        ic("printer", "Printer", G_SHOP, R.drawable.ic_cat_printer, "🖨️", "printer", "ink", "toner", "scanner", "xerox"),
        ic("parcel", "Parcel", G_SHOP, R.drawable.ic_cat_parcel, "📦", "parcel", "porter", "courier", "delivery", "package", "shipping", "heavy package"),
        ic("delivery_truck", "Logistics", G_SHOP, R.drawable.ic_cat_delivery_truck, "🚚", "truck", "cargo", "mover", "packers", "freight", "shifting"),
        ic("books", "Books", G_SHOP, R.drawable.ic_cat_books, "📚", "book", "novel", "kindle", "magazine", "reading", "library"),
        ic("entertainment", "Cinema", G_SHOP, R.drawable.ic_cat_entertainment, "🎬", "entertainment", "cinema", "movie", "theatre", "pvr", "imax"),
        ic("gaming", "Gaming", G_SHOP, R.drawable.ic_cat_gaming, "🎮", "game", "gaming", "beach game", "playstation", "xbox", "steam", "arcade"),
        ic("bowling", "Bowling", G_SHOP, R.drawable.ic_cat_bowling, "🎳", "bowling", "pool", "snooker", "billiards"),
        ic("music", "Music", G_SHOP, R.drawable.ic_cat_music, "🎧", "music", "spotify", "headphone", "concert", "audio"),
        ic("guitar", "Instruments", G_SHOP, R.drawable.ic_cat_guitar, "🎸", "guitar", "piano", "instrument", "music class"),
        ic("microphone", "Podcast / Mic", G_SHOP, R.drawable.ic_cat_microphone, "🎙️", "mic", "podcast", "karaoke", "voice", "recording"),
        ic("subscription", "Subscriptions", G_SHOP, R.drawable.ic_cat_subscription, "🔁", "subscription", "netflix", "prime", "hotstar", "youtube", "ott", "membership", "plan"),
        ic("photography", "Camera", G_SHOP, R.drawable.ic_cat_photography, "📷", "camera", "photo", "studio", "lens", "print", "album"),
        ic("art_paint", "Art & Hobby", G_SHOP, R.drawable.ic_cat_art_paint, "🎨", "art", "drawing", "sketch", "canvas", "hobby", "craft"),
        ic("crackers", "Crackers", G_SHOP, R.drawable.ic_cat_crackers, "🎆", "cracker", "diwali", "firework", "festival"),

        ic("saree", "Saree / Silk", G_SHOP, R.drawable.ic_cat_saree, "🥻", "saree", "silk", "kanchipuram", "pattoo", "pattu", "ethnic wear"),
        ic("kurta", "Kurta / Ethnic", G_SHOP, R.drawable.ic_cat_kurta, "👘", "kurta", "veshti", "dhoti", "kurti", "traditional", "sherwani"),
        ic("jeans", "Jeans / Pants", G_SHOP, R.drawable.ic_cat_jeans, "👖", "jeans", "pants", "trousers", "denim", "chinos", "shorts"),
        ic("sneakers", "Sneakers", G_SHOP, R.drawable.ic_cat_sneakers, "👟", "sneaker", "nike", "adidas", "puma", "running shoe", "kicks"),
        ic("handbag", "Handbag / Purse", G_SHOP, R.drawable.ic_cat_handbag, "👜", "handbag", "purse", "tote", "sling bag", "clutch"),
        ic("belt_leather", "Belt", G_SHOP, R.drawable.ic_cat_belt_leather, "🪢", "belt", "leather", "buckle", "accessories"),
        ic("ring_diamond", "Diamond Ring", G_SHOP, R.drawable.ic_cat_ring_diamond, "💍", "ring", "diamond", "engagement", "solitaire"),
        ic("necklace", "Necklace", G_SHOP, R.drawable.ic_cat_necklace, "📿", "necklace", "chain", "pendant", "bangle", "earring"),
        ic("movie_reel", "Cinema / Movie", G_SHOP, R.drawable.ic_cat_movie_reel, "🎬", "movie", "cinema", "theatre", "pvr", "inox", "bookmyshow", "film"),
        ic("concert_stage", "Concert / Show", G_SHOP, R.drawable.ic_cat_concert_stage, "🎤", "concert", "standup", "live show", "event", "stage", "festival"),
        ic("controller_pro", "Console Gaming", G_SHOP, R.drawable.ic_cat_controller_pro, "🎮", "ps5", "xbox", "nintendo", "steam", "console", "gamepad"),
        ic("vr_headset", "VR / AR", G_SHOP, R.drawable.ic_cat_vr_headset, "🥽", "vr", "meta quest", "headset", "virtual reality", "arcade"),
        ic("chess_board", "Board Games", G_SHOP, R.drawable.ic_cat_chess_board, "♟️", "chess", "board game", "carrom", "uno", "puzzle game"),
        ic("kite", "Kite / Outdoor", G_SHOP, R.drawable.ic_cat_kite, "🪁", "kite", "park", "outdoor", "picnic", "fair"),
        ic("cricket_bat", "Cricket", G_SHOP, R.drawable.ic_cat_cricket_bat, "🏏", "cricket", "bat", "turf", "ipl", "match", "jersey"),
        ic("football", "Football", G_SHOP, R.drawable.ic_cat_football, "⚽", "football", "soccer", "futsal", "boot", "ground"),

        // Finance & Work (33)
        ic("income", "Income", G_FINANCE, R.drawable.ic_cat_income, "💵", "income", "salary", "bonus", "stipend", "dividend", "cashback", "refund", "payout"),
        ic("calendar_pay", "Payday", G_FINANCE, R.drawable.ic_cat_calendar_pay, "📅", "payday", "monthly pay", "allowance", "recurring", "payroll"),
        ic("wallet", "Wallet / Cash", G_FINANCE, R.drawable.ic_cat_wallet, "👛", "wallet", "cash", "pocket money", "petty cash", "spend"),
        ic("investments", "Investments", G_FINANCE, R.drawable.ic_cat_investments, "📈", "invest", "ppf", "post office", "sip", "mutual", "stock", "equity", "nps", "sb"),
        ic("chart_down", "Loss / Expense", G_FINANCE, R.drawable.ic_cat_chart_down, "📉", "loss", "expense", "depreciation", "shortfall", "write off"),
        ic("savings", "Savings", G_FINANCE, R.drawable.ic_cat_savings, "🐷", "saving", "piggy", "fd", "rd", "deposit", "emergency fund", "goal"),
        ic("safe_vault", "Vault / Reserve", G_FINANCE, R.drawable.ic_cat_safe_vault, "🔐", "vault", "reserve", "locker", "corpus", "emergency"),
        ic("gold", "Gold", G_FINANCE, R.drawable.ic_cat_gold, "🪙", "gold", "bullion", "sovereign", "sgb", "coin", "chit"),
        ic("bank", "Bank", G_FINANCE, R.drawable.ic_cat_bank, "🏦", "bank", "branch", "cheque", "bank fee", "neft", "rtgs"),
        ic("atm", "ATM", G_FINANCE, R.drawable.ic_cat_atm, "🏧", "atm", "withdrawal", "cash out"),
        ic("debt", "Debt & EMI", G_FINANCE, R.drawable.ic_cat_debt, "💳", "debt", "emi", "credit", "card", "installment", "repay", "bajaj"),
        ic("lent", "Lent / Loan", G_FINANCE, R.drawable.ic_cat_lent, "🤝", "lent", "loan", "borrow", "owe", "advance", "friend"),
        ic("insurance", "Insurance", G_FINANCE, R.drawable.ic_cat_insurance, "🛡️", "insurance", "lic", "term", "policy", "premium", "health cover"),
        ic("tax", "Tax & Fine", G_FINANCE, R.drawable.ic_cat_tax, "🧾", "tax", "income tax", "fine", "penalty", "challan", "gst", "itr", "stamp"),
        ic("receipt", "Receipt / Bill", G_FINANCE, R.drawable.ic_cat_receipt, "🧾", "receipt", "invoice", "bill copy", "audit", "expense claim"),
        ic("calculator", "Accounting", G_FINANCE, R.drawable.ic_cat_calculator, "🧮", "account", "budget", "calculate", "tax filing", "ca"),
        ic("contract", "Legal / Docs", G_FINANCE, R.drawable.ic_cat_contract, "📜", "legal", "contract", "agreement", "notary", "lawyer", "document", "registration"),
        ic("work", "Work", G_FINANCE, R.drawable.ic_cat_work, "💼", "work", "office", "job", "freelance", "client", "meeting", "cowork"),
        ic("shop", "Business", G_FINANCE, R.drawable.ic_cat_shop, "🏪", "business", "shop", "store", "wholesale", "vendor", "sales", "adv"),
        ic("warehouse", "Inventory", G_FINANCE, R.drawable.ic_cat_warehouse, "🏬", "warehouse", "inventory", "godown", "stock", "bulk"),
        ic("stationery", "Stationery", G_FINANCE, R.drawable.ic_cat_stationery, "✏️", "stationery", "stationary", "pen", "pencil", "notebook", "paper", "printout", "office supply"),
        ic("notebook", "Notebook / Diary", G_FINANCE, R.drawable.ic_cat_notebook, "📓", "notebook", "diary", "journal", "register", "ruled book", "stationery", "stationary", "study"),
        ic("pen", "Pen / Ballpen", G_FINANCE, R.drawable.ic_cat_pen, "🖊️", "pen", "ballpen", "gel pen", "fountain pen", "refill", "ink", "stationery", "stationary"),
        ic("highlighter", "Highlighters", G_FINANCE, R.drawable.ic_cat_highlighter, "🖍️", "highlighter", "marker", "sketch pen", "whiteboard marker", "crayon", "stationery", "stationary"),
        ic("sticky_notes", "Sticky Notes", G_FINANCE, R.drawable.ic_cat_sticky_notes, "🗒️", "sticky notes", "post it", "memo pad", "notepad", "index tabs", "stationery", "stationary"),
        ic("stapler", "Stapler & Clips", G_FINANCE, R.drawable.ic_cat_stapler, "📎", "stapler", "staple pins", "paper clip", "binder clip", "punch", "office supply", "stationery", "stationary"),
        ic("scissors_tape", "Scissors & Glue", G_FINANCE, R.drawable.ic_cat_scissors_tape, "✂️", "scissors", "tape", "cello tape", "glue", "fevicol", "fevistick", "craft", "stationery", "stationary"),
        ic("file_folder", "File & Folder", G_FINANCE, R.drawable.ic_cat_file_folder, "📁", "folder", "file", "binder", "document folder", "envelope", "a4 paper", "xerox", "stationery", "stationary"),
        ic("geometry_ruler", "Geometry / Ruler", G_FINANCE, R.drawable.ic_cat_geometry_ruler, "📐", "ruler", "scale", "geometry", "compass", "protractor", "set square", "math", "stationery", "stationary"),
        ic("calculator", "Calculator", G_FINANCE, R.drawable.ic_cat_calculator, "🧮", "calculator", "scientific calculator", "exam", "accounting", "math", "stationery", "stationary"),
        ic("salary_slip", "Salary", G_FINANCE, R.drawable.ic_cat_salary_slip, "💵", "salary", "payroll", "paycheck", "wage", "stipend", "ctc", "income"),
        ic("credit_card", "Credit Card", G_FINANCE, R.drawable.ic_cat_credit_card, "💳", "credit card", "card bill", "visa", "mastercard", "rupay", "debit card"),
        ic("upi_qr", "UPI / QR Pay", G_FINANCE, R.drawable.ic_cat_upi_qr, "📲", "upi", "qr", "gpay", "phonepe", "paytm", "bhim", "scan pay"),
        ic("piggy_bank", "Piggy Bank", G_FINANCE, R.drawable.ic_cat_piggy_bank, "🐷", "piggy bank", "pocket money", "rd", "recurring deposit", "reserve"),
        ic("stocks_chart", "Stocks / MF", G_FINANCE, R.drawable.ic_cat_stocks_chart, "📈", "stock", "share", "mutual fund", "sip", "nifty", "etf", "zerodha", "groww"),
        ic("crypto_coin", "Crypto", G_FINANCE, R.drawable.ic_cat_crypto_coin, "🪙", "crypto", "bitcoin", "btc", "eth", "web3", "token", "coin"),
        ic("laptop_work", "Office / Laptop", G_FINANCE, R.drawable.ic_cat_laptop_work, "💻", "office", "laptop", "wfh", "remote work", "freelance", "software"),
        ic("briefcase", "Business", G_FINANCE, R.drawable.ic_cat_briefcase, "💼", "business", "client", "consulting", "startup", "corporate", "work"),
        ic("invoice", "Invoice", G_FINANCE, R.drawable.ic_cat_invoice, "🧾", "invoice", "billing", "gst bill", "quotation", "statement"),
        ic("dividend", "Bonus / Cashback", G_FINANCE, R.drawable.ic_cat_dividend, "🎁", "bonus", "cashback", "reward", "dividend", "incentive", "refund"),
        ic("home_loan", "EMI / Home Loan", G_FINANCE, R.drawable.ic_cat_home_loan, "🏠", "emi", "home loan", "mortgage", "installment", "housing loan"),
        ic("coin_stack", "Tips / Change", G_FINANCE, R.drawable.ic_cat_coin_stack, "🪙", "tip", "change", "loose change", "coins", "petty cash"),

        ic("fd_certificate", "Fixed Deposit", G_FINANCE, R.drawable.ic_cat_fd_certificate, "📜", "fd", "fixed deposit", "bond", "term deposit"),
        ic("ppf_shield", "PPF / EPF", G_FINANCE, R.drawable.ic_cat_ppf_shield, "🛡️", "ppf", "epf", "pf", "provident", "sukanya"),
        ic("nps_pension", "NPS / Pension", G_FINANCE, R.drawable.ic_cat_nps_pension, "🏦", "nps", "pension", "retirement", "annuity", "senior"),
        ic("cheque_book", "Cheque Book", G_FINANCE, R.drawable.ic_cat_cheque_book, "🧾", "cheque", "check", "dd", "demand draft", "neft", "rtgs"),
        ic("bank_transfer", "Bank Transfer", G_FINANCE, R.drawable.ic_cat_bank_transfer, "🔄", "bank transfer", "imps", "neft", "remittance", "wire"),
        ic("emi_calendar", "EMI Due", G_FINANCE, R.drawable.ic_cat_emi_calendar, "📅", "emi due", "due date", "autopay", "standing instruction"),
        ic("audit_magnifier", "Audit / CA", G_FINANCE, R.drawable.ic_cat_audit_magnifier, "🔍", "audit", "ca", "accountant", "gst filing", "itr", "bookkeeping"),
        ic("tax_refund", "Tax Refund", G_FINANCE, R.drawable.ic_cat_tax_refund, "💵", "tax refund", "tds", "reimbursement", "claim"),
        ic("dividend_tree", "Compound Growth", G_FINANCE, R.drawable.ic_cat_dividend_tree, "🌳", "compound", "wealth", "corpus", "roi", "returns", "yield"),
        ic("office_chair", "Office Setup", G_FINANCE, R.drawable.ic_cat_office_chair, "🪑", "office chair", "desk setup", "ergonomic", "workstation"),
        ic("desk_lamp", "Study / Desk Lamp", G_FINANCE, R.drawable.ic_cat_desk_lamp, "💡", "desk lamp", "study", "workspace"),
        ic("whiteboard", "Presentation", G_FINANCE, R.drawable.ic_cat_whiteboard, "📊", "whiteboard", "meeting", "workshop", "seminar", "training"),
        ic("id_badge", "ID / Pass", G_FINANCE, R.drawable.ic_cat_id_badge, "🪪", "id card", "badge", "lanyard", "employee", "access"),
        ic("stamp_seal", "Stamp / Notary", G_FINANCE, R.drawable.ic_cat_stamp_seal, "📮", "stamp", "notary", "registration", "affidavit", "deed"),

        // Family & Culture (33)
        ic("transfer", "Family", G_FAMILY, R.drawable.ic_cat_transfer, "👨‍👩‍👦", "family", "transfer to family", "amma", "ammachi", "appa", "mom", "dad", "parent", "home send"),
        ic("gifts", "Gifts", G_FAMILY, R.drawable.ic_cat_gifts, "🎁", "gift", "present", "return gift", "surprise", "hamper"),
        ic("bouquet", "Flowers", G_FAMILY, R.drawable.ic_cat_bouquet, "💐", "bouquet", "rose", "flower", "garland", "florist"),
        ic("wedding", "Marriage", G_FAMILY, R.drawable.ic_cat_wedding, "💒", "marriage", "wedding", "engagement", "moi", "anniversary", "reception"),
        ic("birthday", "Birthday", G_FAMILY, R.drawable.ic_cat_birthday, "🎈", "birthday", "party", "balloon", "treat", "celebrat"),
        ic("crown", "VIP / Special", G_FAMILY, R.drawable.ic_cat_crown, "👑", "vip", "special", "premium", "luxury", "royal", "reward"),
        ic("trophy", "Achievement", G_FAMILY, R.drawable.ic_cat_trophy, "🏆", "trophy", "award", "prize", "win", "bonus win"),
        ic("star_badge", "Favorite", G_FAMILY, R.drawable.ic_cat_star_badge, "⭐", "star", "favorite", "featured", "top", "best"),
        ic("devotional", "Devotional", G_FAMILY, R.drawable.ic_cat_devotional, "🪔", "devotional", "pooja", "puja", "diya", "spiritual", "sabarimala"),
        ic("temple_gopuram", "Temple", G_FAMILY, R.drawable.ic_cat_temple_gopuram, "🛕", "temple", "kovil", "gopuram", "tirupati", "palani", "darshan", "archanai"),
        ic("mosque", "Mosque / Prayer", G_FAMILY, R.drawable.ic_cat_mosque, "🕌", "mosque", "masjid", "eid", "ramzan", "prayer", "dargah"),
        ic("candle", "Candle / Decor", G_FAMILY, R.drawable.ic_cat_candle, "🕯️", "candle", "church", "christmas", "aroma", "incense", "agarbatti"),
        ic("charity", "Charity", G_FAMILY, R.drawable.ic_cat_charity, "❤️", "charity", "donation", "ngo", "help", "trust", "orphanage"),
        ic("education", "Education", G_FAMILY, R.drawable.ic_cat_education, "🎓", "education", "college", "school", "tuition", "course", "exam", "udemy", "degree", "fee"),
        ic("toys", "Toys", G_FAMILY, R.drawable.ic_cat_toys, "🧸", "toy", "teddy", "doll", "kids", "lego", "play"),
        ic("baby", "Baby", G_FAMILY, R.drawable.ic_cat_baby, "🍼", "baby", "infant", "diaper", "stroller", "child"),
        ic("pets", "Pets", G_FAMILY, R.drawable.ic_cat_pets, "🐾", "pet", "vet", "pet food", "grooming pet"),
        ic("cat", "Cat", G_FAMILY, R.drawable.ic_cat_cat, "🐱", "cat", "kitten", "kitty", "cat food"),
        ic("dog", "Dog", G_FAMILY, R.drawable.ic_cat_dog, "🐶", "dog", "puppy", "dog food", "kennel"),
        ic("aquarium", "Aquarium", G_FAMILY, R.drawable.ic_cat_aquarium, "🐠", "aquarium", "fish tank", "pet fish", "goldfish"),
        ic("garden", "Garden", G_FAMILY, R.drawable.ic_cat_garden, "🪴", "garden", "plant", "nursery", "pot", "seed", "balcony"),
        ic("pine_tree", "Nature / Park", G_FAMILY, R.drawable.ic_cat_pine_tree, "🌲", "forest", "tree", "park", "eco", "farm"),
        ic("umbrella", "Rain / Weather", G_FAMILY, R.drawable.ic_cat_umbrella, "☂️", "umbrella", "rain", "monsoon", "weather"),
        ic("moon_stars", "Night / Sleep", G_FAMILY, R.drawable.ic_cat_moon_stars, "🌙", "night", "sleep", "late night", "moon"),
        ic("rainbow", "Leisure", G_FAMILY, R.drawable.ic_cat_rainbow, "🌈", "rainbow", "leisure", "weekend", "outing", "hangout"),
        ic("alarm_clock", "Time / Late Fee", G_FAMILY, R.drawable.ic_cat_alarm_clock, "⏰", "clock", "alarm", "time", "late fee", "reminder"),
        ic("sports", "Sports", G_FAMILY, R.drawable.ic_cat_sports, "🏏", "sport", "cricket", "football", "soccer", "turf", "ball", "bat"),
        ic("badminton", "Badminton", G_FAMILY, R.drawable.ic_cat_badminton, "🏸", "badminton", "shuttle", "racket", "tennis"),
        ic("swimming", "Swimming", G_FAMILY, R.drawable.ic_cat_swimming, "🏊", "swim", "pool", "swimming", "aqua"),
        ic("puzzle", "Board Games", G_FAMILY, R.drawable.ic_cat_puzzle, "🧩", "puzzle", "board game", "chess", "carrom", "ludo"),
        ic("globe_news", "News & World", G_FAMILY, R.drawable.ic_cat_globe_news, "🌍", "news", "world", "globe", "international", "media"),
        ic("misc", "Explore / Other", G_FAMILY, R.drawable.ic_cat_misc, "🧭", "explore", "explore new", "other", "misc", "initial"),
        ic("tag_label", "General Tag", G_FAMILY, R.drawable.ic_cat_tag_label, "🏷️", "general", "uncategorized", "tag", "default", "category"),
        ic("diya_lamp", "Diya / Pooja", G_FAMILY, R.drawable.ic_cat_diya_lamp, "🪔", "diya", "pooja", "deepam", "diwali", "karthigai", "lamp"),
        ic("rangoli", "Rangoli", G_FAMILY, R.drawable.ic_cat_rangoli, "🌸", "rangoli", "pongal decor", "festival", "flower decor"),
        ic("kolam_lotus", "Kolam / Lotus", G_FAMILY, R.drawable.ic_cat_kolam_lotus, "🪷", "kolam", "lotus", "margazhi", "navaratri"),
        ic("church", "Church", G_FAMILY, R.drawable.ic_cat_church, "⛪", "church", "christmas", "chapel", "sunday", "donation"),
        ic("kalash", "Kalash / Ritual", G_FAMILY, R.drawable.ic_cat_kalash, "🏺", "kalash", "gruhapravesam", "housewarming", "homam", "ceremony"),
        ic("wedding_card", "Wedding Invite", G_FAMILY, R.drawable.ic_cat_wedding_card, "💌", "invite", "invitation", "moi", "shagun", "envelope"),
        ic("baby_stroller", "Baby Gear", G_FAMILY, R.drawable.ic_cat_baby_stroller, "🍼", "stroller", "pram", "crib", "diaper", "newborn", "infant"),
        ic("school_bus", "School Bus", G_FAMILY, R.drawable.ic_cat_school_bus, "🚌", "school bus", "van fee", "tuition bus", "kids travel"),
        ic("graduation_cap", "College / Degree", G_FAMILY, R.drawable.ic_cat_graduation_cap, "🎓", "graduation", "college", "degree", "semester", "university", "tuition"),
        ic("report_card", "Exam / Fees", G_FAMILY, R.drawable.ic_cat_report_card, "📝", "exam fee", "report card", "course fee", "certification"),
        ic("donation_box", "Charity Box", G_FAMILY, R.drawable.ic_cat_donation_box, "❤️", "hundi", "charity box", "orphanage", "ngo", "seva", "help"),
        ic("elder_cane", "Elder Care", G_FAMILY, R.drawable.ic_cat_elder_cane, "🦯", "elder", "grandparent", "senior care", "thatha", "paati"),
        ic("family_photo", "Family Photo", G_FAMILY, R.drawable.ic_cat_family_photo, "🖼️", "family photo", "portrait", "frame", "album", "memory"),
        ic("festival_lantern", "Lantern", G_FAMILY, R.drawable.ic_cat_festival_lantern, "🏮", "lantern", "celebration", "lights", "festive")
    )

    val ALL_ICONS: List<CategoryPackIcon> = BASE_ICONS + CategoryIconCatalogExtra.ICONS

    private val BY_ID: Map<String, CategoryPackIcon> = ALL_ICONS.associateBy { it.id }

    private fun matchesKeyword(text: String, kw: String): Boolean {
        if (text.isEmpty() || kw.isEmpty()) return false
        return if (kw.length <= 3 && kw.all { it.isLetterOrDigit() }) {
            Regex("\\b${Regex.escape(kw)}\\b").containsMatchIn(text)
        } else {
            text.contains(kw)
        }
    }

    fun iconsInGroup(group: String): List<CategoryPackIcon> =
        if (group == "All") ALL_ICONS else ALL_ICONS.filter { it.group == group }

    fun encodePackIcon(id: String?): String? {
        val clean = id?.trim()?.lowercase()?.removePrefix(PACK_PREFIX) ?: return null
        return if (clean in BY_ID) "$PACK_PREFIX$clean" else null
    }

    fun extractPackIconId(iconKey: String?): String? {
        val raw = iconKey?.trim() ?: return null
        if (!raw.startsWith(PACK_PREFIX)) return null
        val id = raw.removePrefix(PACK_PREFIX).trim().lowercase()
        return id.takeIf { it in BY_ID }
    }

    fun findById(id: String?): CategoryPackIcon? =
        id?.trim()?.lowercase()?.removePrefix(PACK_PREFIX)?.let { BY_ID[it] }

    fun findByIconKey(iconKey: String?): CategoryPackIcon? =
        extractPackIconId(iconKey)?.let { BY_ID[it] }

    @DrawableRes
    fun drawableResForIconKey(iconKey: String?): Int? = findByIconKey(iconKey)?.drawableRes

    fun fallbackEmojiForIconKey(iconKey: String?): String? = findByIconKey(iconKey)?.fallbackEmoji

    /**
     * Resolves the best 3D pack icon for any category:
     * 1. Explicit `pack:<id>` key saved by the user.
     * 2. Dynamic auto-match by category name, parent name, or income flag so existing
     *    normal-emoji categories automatically render with the 3D clay pack.
     * 3. Fallback default 3D icon (`income` for income categories, `tag_label` otherwise).
     */
    fun resolveIconForCategory(
        name: String?,
        parentName: String? = null,
        isIncome: Boolean = false,
        iconKey: String? = null
    ): CategoryPackIcon {
        findByIconKey(iconKey)?.let { return it }
        val cleanName = name.orEmpty()
        bestAutoMatch(cleanName, parentName, isIncome)?.let { return it }
        // Try matching Cashew PNG stem (e.g. "motor-bike(2).png" -> "motor bike")
        if (!iconKey.isNullOrBlank() &&
            !iconKey.startsWith(CategoryEmojiHelper.CUSTOM_EMOJI_PREFIX) &&
            iconKey != "category" && iconKey != "image.png"
        ) {
            val stem = iconKey.trim().lowercase()
                .substringAfterLast('/')
                .removeSuffix(".png").removeSuffix(".svg").removeSuffix(".webp")
                .replace(Regex("""\(\d+\)$"""), "")
                .replace('-', ' ').replace('_', ' ').trim()
            if (stem.isNotEmpty()) {
                bestAutoMatch(stem, null, isIncome)?.let { return it }
            }
        }
        return if (isIncome) BY_ID["income"]!! else BY_ID["tag_label"]!!
    }

    /**
     * Dynamically scores and ranks the most relevant pack icons for a given category/parent name.
     */
    fun suggestPackIcons(
        categoryName: String,
        parentName: String? = null,
        isIncome: Boolean = false,
        limit: Int = 8
    ): List<CategoryPackIcon> {
        val nameLower = categoryName.trim().lowercase()
        val parentLower = parentName?.trim()?.lowercase().orEmpty()
        if (nameLower.isBlank() && parentLower.isBlank()) {
            return if (isIncome) {
                listOfNotNull(
                    BY_ID["income"], BY_ID["calendar_pay"], BY_ID["kulfi"], BY_ID["shop"],
                    BY_ID["investments"], BY_ID["savings"], BY_ID["work"], BY_ID["transfer"]
                ).take(limit)
            } else {
                ALL_ICONS.take(limit)
            }
        }

        val scored = ALL_ICONS.map { icon ->
            var score = 0
            if (nameLower.isNotBlank()) {
                if (nameLower == icon.id || nameLower == icon.label.lowercase()) score += 100
                for (kw in icon.keywords) {
                    if (matchesKeyword(nameLower, kw)) score += 30 + kw.length
                }
            }
            if (parentLower.isNotBlank()) {
                if (parentLower == icon.id || parentLower == icon.label.lowercase()) score += 40
                for (kw in icon.keywords) {
                    if (matchesKeyword(parentLower, kw)) score += 14 + kw.length / 2
                }
            }
            if (isIncome && icon.id == "income") score += 20
            icon to score
        }

        val matches = scored.filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }
        if (matches.size >= limit) return matches.take(limit)
        val remainder = ALL_ICONS.filter { it !in matches }
        return (matches + remainder).take(limit)
    }

    fun bestAutoMatch(
        categoryName: String,
        parentName: String? = null,
        isIncome: Boolean = false
    ): CategoryPackIcon? {
        val nameLower = categoryName.trim().lowercase()
        val parentLower = parentName?.trim()?.lowercase().orEmpty()
        if (nameLower.isBlank() && parentLower.isBlank()) return if (isIncome) BY_ID["income"] else null
        return ALL_ICONS.maxByOrNull { icon ->
            var score = 0
            if (nameLower == icon.id || nameLower == icon.label.lowercase()) score += 100
            for (kw in icon.keywords) {
                if (matchesKeyword(nameLower, kw)) score += 30 + kw.length
                if (parentLower.isNotBlank() && matchesKeyword(parentLower, kw)) score += 14 + kw.length / 2
            }
            if (isIncome && icon.id == "income") score += 20
            score
        }?.takeIf { icon ->
            icon.keywords.any { matchesKeyword(nameLower, it) || (parentLower.isNotBlank() && matchesKeyword(parentLower, it)) } ||
                nameLower == icon.id || nameLower == icon.label.lowercase() ||
                (isIncome && icon.id == "income")
        }
    }
}
