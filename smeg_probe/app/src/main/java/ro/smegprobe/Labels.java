package ro.smegprobe;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Etichete si explicatii prietenoase pentru setarile unitatii (restul se humanizeaza automat). */
final class Labels {
    private static final Map<String, String> LABEL = new HashMap<>();
    private static final Map<String, String> HELP = new HashMap<>();
    private static final Map<String, String> SECTION = new HashMap<>();
    private static final Map<String, String> SECTION_HELP = new HashMap<>();

    private Labels() { }

    private static void put(String section, String name, String label, String help) {
        LABEL.put(section + "." + name, label);
        if (help != null) HELP.put(section + "." + name, help);
    }

    static {
        // Internet
        put("internet", "Web_active", "Browser web", "Browserul integrat al unitatii este pornit.");
        put("internet", "PSA_portal_active", "Portal PSA", "Pagina de start / portalul Peugeot al unitatii.");
        put("internet", "Smartapps", "Aplicatii Smart", "Aplicatiile smart (servicii online) sunt permise.");
        put("internet", "smartapps_service_active", "Serviciu Smart Apps", "Serviciul Smart Apps este activ.");
        put("internet", "smartapps_positioning_active", "Smart Apps: pozitie", "Smart Apps poate folosi pozitia GPS.");
        put("internet", "Wifi_active", "WiFi (dongle USB)", "Internet prin adaptor WiFi USB (necesita hardware).");
        put("internet", "Handbrake_consideration", "Blocheaza cu frana de mana", "Internetul se blocheaza cand frana de mana este trasa.");
        put("internet", "Speed_Internet_Lock", "Blocare internet peste viteza", "Viteza (km/h) peste care internetul este blocat. 0 = fara blocare.");
        put("internet", "Energy_type", "Tip alimentare", "Modul de gestionare a energiei pentru modulul de conectivitate.");
        put("internet", "URL_Welcome_Page", "Pagina de start", "Adresa deschisa la pornirea browserului.");
        put("internet", "URL_Proxy", "Proxy", "Proxy-ul folosit de browser (gol = fara proxy).");
        put("internet", "URL_PSA_portal", "Adresa portalului PSA", "Calea locala a portalului Peugeot.");
        put("internet", "3G_EEM_only", "3G doar CDC-EEM", "Cheia 3G este folosita doar in modul CDC-EEM.");
        put("internet", "Smartapps_positioning_active", "Smart Apps: pozitie", "Smart Apps poate folosi pozitia GPS.");

        // Bluetooth / telefon
        put("BT_data", "m_activation", "Bluetooth pornit", "Bluetooth-ul unitatii este activat.");
        put("BT_data", "m_visibility", "Vizibil pentru dispozitive", "Unitatea poate fi gasita de telefon la imperechere.");
        put("BT_data", "m_connected", "Telefon conectat", "Exista un telefon conectat in acest moment.");
        put("BT_data", "m_sync_mode", "Sincronizare agenda", "Modul de sincronizare a contactelor cu telefonul.");
        put("BT_data", "BT_device_name", "Nume Bluetooth", "Numele cu care unitatea apare pe telefon.");
        put("BT_data", "bt_localDeviceName", "Nume local Bluetooth", "Numele local folosit de modulul Bluetooth.");
        put("BT_data", "bt_bluetoothIsOn", "Bluetooth pornit (setare)", "Setarea interna care porneste Bluetooth-ul.");
        put("BT_data", "bt_visibilityIsOn", "Vizibilitate (setare)", "Setarea interna de vizibilitate Bluetooth.");
        put("BT_data", "m_passkey", "Cod de imperechere (PIN)", "PIN-ul folosit la imperecherea cu telefonul.");
        put("BT_data", "bt_microphone_ADC_gain", "Castig microfon", "Sensibilitatea microfonului pentru apeluri.");
        put("BT_data", "bt_microphone_DAC_gain", "Castig difuzor", "Nivelul audio al difuzorului in apeluri.");
        put("BT_data", "m_last_HFP_bdaddress", "Ultimul telefon (HFP)", "Adresa ultimului telefon conectat pentru apeluri.");
        put("BT_data", "m_last_A2DP_bdaddress", "Ultimul dispozitiv audio", "Adresa ultimului telefon pentru muzica Bluetooth.");
        put("BT_data", "m_last_AVRCP_bdaddress", "Ultimul dispozitiv AVRCP", "Adresa ultimului dispozitiv pentru comenzi multimedia.");
        put("EC_NR_data", "p_nr_attenuation", "Atenuare zgomot", "Reducerea zgomotului la microfon in apeluri.");
        put("EC_NR_data", "p_far_out_amplify", "Amplificare voce", "Amplificarea vocii indepartate in apeluri.");
        put("phone", "redirect", "Redirectionare apeluri", "Setari pentru redirectionarea apelurilor.");
        put("repertory", "repertory_size", "Marime agenda", "Numarul de contacte pastrate.");

        // Navigatie / harta / trafic
        put("navigation", "AvoidToll", "Evita drumuri cu taxa", "Rutarea ocoleste drumurile cu plata.");
        put("navigation", "AvoidFerry", "Evita feriboturi", "Rutarea ocoleste traversarile cu feribotul.");
        put("navigation", "DEMONSTRATION_MODE", "Mod demonstratie", "Navigatia ruleaza in mod demonstrativ.");
        put("navigation", "SinglePath", "Un singur traseu", "Afiseaza o singura varianta de traseu.");
        put("navigation", "SpeedLimit_Visual_Activation", "Arata limita de viteza", "Afiseaza limita de viteza pe harta.");
        put("navigation", "SpeedTrap_Alert_Visual_Activation", "Alerta vizuala radare", "Afiseaza avertizari pentru radare.");
        put("navigation", "SpeedTrap_Alert_Beep_Activation", "Alerta sonora radare", "Semnal sonor la apropierea de radare.");
        put("navigation", "Diag_SpeedTrap_Activation", "Radare active", "Functia de avertizare radare este activa.");
        put("navigation", "Diag_SpeedLimit_Activation", "Limita de viteza activa", "Functia de afisare a limitei de viteza este activa.");
        put("navigation", "EcoCriteria", "Criteriu ecologic", "Rutarea favorizeaza consumul redus.");
        put("navigation", "MinTimeOrDist", "Rutare timp/distanta", "Alege traseul dupa timp sau dupa distanta.");
        put("navigation", "InfoTrafficUse", "Foloseste traficul", "Rutarea tine cont de informatiile de trafic.");
        put("navigation", "HW_GPS_Reset", "Reset GPS", "Reseteaza modulul GPS (diagnostic).");
        put("map", "DRM", "Harta activata (DRM)", "Harta instalata este activata prin codul DRM.");
        put("map", "MAP_COLOR", "Culoare harta", "Schema de culori a hartii.");
        put("map", "MAP_ORIENT", "Orientare harta", "Harta orientata nord sau dupa directia de mers.");
        put("map", "MAP_SCALE", "Scala harta", "Nivelul de zoom implicit.");
        put("map", "MAP_SIZE", "Marime harta", "Modul de afisare a hartii.");
        put("map", "MAP_ZOOM_AUTO", "Zoom automat", "Zoom automat in functie de viteza.");
        put("TMC", "Traffic_information", "Informatii trafic", "Recepteaza informatii de trafic RDS-TMC.");
        put("TMC", "TMC_TTS_Activation", "Trafic citit vocal", "Anunturile de trafic sunt citite cu voce.");
        put("TMC", "Range", "Raza trafic", "Raza (km) pentru informatiile de trafic.");
        put("TMC", "Filter_type", "Filtru trafic", "Ce tipuri de informatii de trafic sunt afisate.");

        // Afisaj / sunet / radio
        put("display", "External_Temperature", "Temperatura exterioara", "Afiseaza temperatura de afara.");
        put("display", "Alerts_Present", "Alerte afisate", "Afiseaza alerte pe ecran.");
        put("display", "Language_Unit", "Limba / unitati", "Limba si unitatile de masura ale unitatii.");
        put("display", "Matrix_Display", "Afișaj matrice", "Tipul de afisaj al unitatii.");
        put("display", "LCD_Display", "Afișaj LCD", "Afisajul LCD este prezent.");
        put("display", "JDA_Present", "Afișaj JDA", "Afisajul auxiliar JDA este prezent.");
        for (int i = 1; i <= 12; i++)
            put("display", "Harm_" + i, "Tema grafica " + i, "Tema/harmonia " + i + " este disponibila.");
        put("display_configuration", "Auto_Day_Night_Mode", "Mod zi/noapte automat", "Schimba automat luminozitatea zi/noapte.");
        put("display_configuration", "Map_Colour_Mode", "Culori harta zi/noapte", "Schema de culori a hartii pentru zi/noapte.");
        put("display_configuration", "Display_Color", "Culoare afisaj", "Culoarea de baza a interfetei.");
        put("display_configuration", "Default_Display_Color", "Culoare implicita", "Culoarea implicita a interfetei.");
        put("display_configuration", "Backlight_Command_Type", "Comanda iluminare", "Tipul de comanda pentru iluminarea ecranului.");
        put("display_configuration", "Selected_Display", "Afisaj selectat", "Ecranul principal folosit.");
        put("display", "Animations_Enabled", "Animatiile interfetei", "Tranzitii si animatii in meniu.");
        put("display", "Text_Scrolling_Enabled", "Derulare text", "Textul lung defileaza automat.");
        put("clock", "Clock_Display", "Ceas afisat", "Ceasul este afisat pe ecran.");
        put("clock", "Time_Zone", "Fus orar", "Fusul orar folosit de ceas.");
        put("clock", "GPS_Slaved", "Ceas sincronizat GPS", "Ceasul este setat automat de la GPS.");
        put("audio", "Volume_limit", "Limita volum", "Volumul maxim permis.");
        put("audio", "Fader", "Fader fata/spate", "Distributia sunetului fata/spate.");
        put("audio", "Bal", "Balans stanga/dreapta", "Distributia sunetului stanga/dreapta.");
        put("audio", "AVC", "Volum automat dupa viteza", "Volumul creste automat cu viteza.");
        put("audio", "Arkamys_option", "Procesare Arkamys", "Procesarea audio Arkamys.");
        put("audio", "Audio_export_conf", "Ieșire audio", "Configuratia iesirii audio.");
        put("audio", "STT_attenuation", "Atenuare voce", "Cat scade volumul muzicii cand vorbeste ghidajul.");
        put("audio", "Volume_Curves", "Curba de volum", "Curba de raspuns a volumului.");
        put("audio", "Auxiliary_Input", "Intrare AUX", "Intrarea audio auxiliara.");
        put("tuner", "AM", "Radio AM", "Banda AM este disponibila.");
        put("tuner", "Country", "Tara radio", "Regiunea pentru benzi si RDS.");
        put("tuner", "Antennas_number", "Numar antene", "Cate antene foloseste tunerul.");
        put("tuner", "TA_mode", "Anunturi trafic (TA)", "Anunturile de trafic intrerup redarea.");
        put("tuner", "AF_mode", "Frecvente alternative (AF)", "Trece automat pe o frecventa mai buna.");
        put("tuner", "REG_mode", "Mod regional (REG)", "Pastreaza programul regional.");
        put("tuner", "PTY_mode", "Tip program (PTY)", "Filtreaza dupa tipul emisiunii.");
        put("tuner", "Radio_Logo", "Logo posturi", "Afiseaza logo-urile posturilor.");
        put("tuner_DAB", "DAB", "Radio DAB", "Receptia digitala DAB/DAB+.");
        put("tuner_DAB", "DAB_announcements", "Anunturi DAB", "Anunturile digitale de trafic/stiri.");

        // Camere / vehicul / calculator
        put("AAS", "AAS_Front_Present", "Camera fata", "Camera video frontala este prezenta.");
        put("AAS", "AAS_Rear_Present", "Camera spate", "Camera de marsarier este prezenta.");
        put("AAS", "AVR_Brightness", "Luminozitate video", "Luminozitatea imaginii de la camera.");
        put("AAS", "AVR_Contrast", "Contrast video", "Contrastul imaginii de la camera.");
        put("AAS", "AVR_Chroma", "Saturatie video", "Saturatia culorilor imaginii de la camera.");
        put("AAS", "AVR_Hue_ADV", "Nuantă video", "Nuantă culorilor pentru intrarea video.");
        put("AAS", "AVR_Picture_Template", "Profil imagine", "Profilul de imagine pentru camera.");
        put("vehicle_configuration", "Auto_Headlights", "Faruri automate", "Farurile pornesc automat.");
        put("vehicle_configuration", "Auto_Rear_Wiper", "Stergator spate automat", "Stergatorul spate porneste automat.");
        put("vehicle_configuration", "Auto_Rear_View", "Vedere spate automata", "Camera spate porneste la marsarier.");
        put("vehicle_configuration", "Welcome_Lighting", "Iluminare de intampinare", "Luminile pornesc la descuiere.");
        put("vehicle_configuration", "Speed_Limiter_Stop", "Limitator de viteza", "Limitatorul de viteza este disponibil.");
        put("vehicle_configuration", "Remote_Doors_Locking", "Incuietoare centralizata", "Usile se inchid centralizat.");
        put("vehicle_configuration", "Boot_Perm_Locking", "Blocare portbagaj", "Portbagajul se blocheaza odata cu usile.");
        put("vehicle_configuration", "Driver_Welcome", "Mesaj sofer", "Mesaj de intampinare pentru sofer.");
        put("vehicle_configuration", "Ambience_Lightning", "Iluminare ambientala", "Lumini de ambient in habitaclu.");
        put("vehicle_configuration", "Vehicle_Type", "Tip vehicul", "Codul tipului de vehicul din telecodare.");
        put("vehicle_configuration", "Bodywork_Type", "Tip caroserie", "Codul caroseriei vehiculului.");
        put("Air_conditioning", "mono_present", "Climatizare mono", "Climatizare cu o singura zona.");
        put("Air_conditioning", "bizone_mix", "Climatizare pe doua zone", "Soferul si pasagerul au temperaturi separate.");
        put("Air_conditioning", "rear_clim_present", "Climatizare spate", "Climatizare pentru locurile din spate.");
        put("Air_conditioning", "AC_max_present", "AC MAX", "Functia de racire maxima.");
        put("Air_conditioning", "AQS_present", "Senzor calitate aer", "Recirculare automata dupa calitatea aerului.");
        put("Air_conditioning", "type_clim", "Tip climatizare", "Manual (RFT) sau automat (RFTA).");
        put("Air_conditioning", "air_recycling_present", "Recirculare habitaclu", "Butonul de recirculare a aerului.");
        // --- Oficial DiagBox (tabelele de telecodare) ---
        put("internet", "Energy_type", "Energia vehiculului", "Benzina, Diesel, benzina+baterie sau Diesel+baterie.");
        put("tuner", "Antennas_number", "Numar antene radio", "1 antena fara plafon panoramic, 2 cu plafon panoramic.");
        put("tuner", "Antenna1_config", "Antena FM1/AM", "Tipul antenei principale (activa/pasiva).");
        put("tuner", "Antenna2_config", "Antena FM2", "Tipul antenei secundare (activa/pasiva).");
        put("TMC_Auto", "Favourite_TMC_SID", "SID preferat (TMC auto)", "Stafia TMC preferata (58).");
        put("drive", "stt_fct_present", "Stop & Start", "Functia Stop & Start a masinii.");
        put("drive", "cpk_fct_present", "Parcare asistata", "Functia de parcare asistata.");
        put("drive", "stt_push_present", "Buton Stop & Start", "Afiseaza butonul Stop & Start in meniu.");
        put("drive", "cpk_push_present", "Buton parcare semiautomata", "Afiseaza butonul de parcare asistata.");
        put("drive", "aas_push_present", "Buton asistenta parcare", "Afiseaza butonul de asistenta la parcare.");
        put("drive", "check_push_present", "Buton CHECK", "Afiseaza butonul CHECK.");
        put("drive", "cafr_push_present", "Buton alerta coliziune (probabil)", "Afiseaza meniul de alerta/risk de coliziune.");
        put("drive", "afil_push_present", "Buton unghi mort (probabil)", "Afiseaza meniul de monitorizare unghi mort.");
        put("drive", "rlvv_push_present", "Buton parasire banda (probabil)", "Afiseaza meniul de avertizare parasire banda.");
        put("drive", "avp_push_present", "Buton vedere panoramica", "Afiseaza butonul de asistenta panoramica.");
        put("drive", "artiv_push_present", "Buton faza lunga (probabil)", "Afiseaza butonul asistent faza lunga.");
        put("drive", "xvv_push_present", "Buton alerta distanta (probabil)", "Afiseaza butonul de alerta distanta.");
        put("drive", "maint_display_present", "Afisare mentenanta", "Afiseaza datele de mentenanta in meniu.");
        put("drive", "perso_push_present", "Buton Personalizare (meniu)",
                "Afiseaza intrarea de personalizare in meniul vehiculului (optiunile de confort).");
        put("drive", "check_display_present", "Meniu CHECK (afisare)",
                "Afiseaza meniul CHECK cu avertizari si starea sistemelor.");
        put("drive", "aas_display_present", "Meniu asistenta parcare (afisare)",
                "Afiseaza pagina de asistenta la parcare.");
        put("audio", "Audio_Config", "Configuratie audio", "Configuratia audio (aprox. 3 = multiplexat).");
        put("tuner_DAB", "Antenna_config", "Configuratie antena DAB", "Configuratia antenei DAB.");
        put("VAN", "VMF_VCCF", "Comenzi volan (VMF/VCCF)", "Configuratia comenzilor de pe volan.");
        put("trip_computer", "Trip_page_activation", "Calculator de bord (pagini)", "Afiseaza paginile calculatorului de bord: consum, autonomie, distanta.");
        put("trip_computer", "Trip_popup_activation", "Pop-up calculator", "Afiseaza un rezumat la oprirea motorului.");
        put("trip_computer", "Trip_cycling", "Ciclism", "Modul pentru bicicleta.");

        // Teme grafice HARMONY (din documentatia de telecodare / firmware)
        put("display", "Harm_1", "Tema 1 (clasic)", "Tema grafica HARMONY 1: aspect clasic, fundal inchis. Se aplica dupa repornirea unitatii.");
        put("display", "Harm_2", "Tema 2 (albastra)", "Tema grafica HARMONY 2: accente albastre. Se aplica dupa repornire.");
        put("display", "Harm_3", "Tema 3 (verde)", "Tema grafica HARMONY 3: accente verzi. Se aplica dupa repornire.");
        put("display", "Harm_4", "Tema 4 (rosie)", "Tema grafica HARMONY 4: accente rosii. Se aplica dupa repornire.");
        put("display", "Harm_5", "Tema 5 (gri)", "Tema grafica HARMONY 5: tonuri gri. Se aplica dupa repornire.");
        put("display", "Harm_6", "Tema 6 (neagra)", "Tema grafica HARMONY 6: fundal negru, contrast ridicat. Se aplica dupa repornire.");
        put("vehicle_configuration", "Adaptable_Lightning", "Iluminare adaptiva",
                "Iluminarea din habitaclu isi schimba intensitatea in functie de lumina de afara.");
        put("drive", "avp_fct_present", "Vedere panoramica (AVP)",
                "Functia de asistenta panoramica: afiseaza imaginea camerelor de parcare.");
        put("Air_conditioning", "type_dist", "Distributie aer",
                "Configuratia clapetelor de distributie a aerului (parbriz, fata, picioare).");
        put("diag", "DAB_Activity_Threshold", "Prag activitate DAB",
                "Pragul dupa care unitatea considera ca modulul DAB este activ (folosit la diagnosticare).");
        put("diag", "Radio_Activity_Threshold", "Prag activitate radio",
                "Pragul dupa care unitatea considera ca tunerul FM/AM este activ (folosit la diagnosticare).");

        // Limite generale
        for (String k : new String[]{"Speed_Video", "Speed_Navigation", "Speed_Phone", "Speed_Radio",
                "Speed_AddressBook", "Speed_Data", "Speed_Help"})
            put("general", k, labelSpeed(k), "Viteza (km/h) peste care functia este blocata.");

        // Sistem / diagnostic
        put("supervisor", "VIN", "VIN", "Seriile de sasiu ale vehiculului.");
        put("supervisor", "Current_Language", "Limba curenta", "Limba interfetei unitatii.");
        put("supervisor", "Last_Source", "Ultima sursa audio", "Sursa audio folosita ultima data.");
        put("supervisor", "CD_SW_Version", "Versiune software CD", "Versiunea software a modulului CD.");
        put("diag", "Vehicle_Brand", "Marca vehiculului", "Codul marcii din telecodare.");
        put("diag", "Telecoding_date", "Data telecodarii", "Data la care unitatea a fost telecodata.");
        put("diag", "Telecoding_site", "Locul telecodarii", "Locul unde a fost facuta telecodarea.");
        put("diag", "Vin_crypted", "VIN criptat", "VIN-ul stocat criptat (date binare).");
        put("diag", "Violation_attempt", "Incercari de acces", "Incercari de acces nepermis inregistrate.");
        put("map", "DRM", "Harta activata (DRM)", "Harta instalata este activata prin codul DRM.");
        put("picture", "wallpaper_screen", "Imagine de fundal", "Imaginea afisata pe ecran.");
        put("picture", "welcome_screen", "Ecran de bun venit", "Imaginea de la pornire.");

        // Titluri de secțiuni
        section("internet", "Internet & aplicatii", "Browser, portal, Smart Apps si conectivitate.");
        section("BT_data", "Bluetooth & telefon", "Bluetooth, vizibilitate, apeluri si agenda.");
        section("phone", "Telefon", "Apeluri si redirectionari.");
        section("repertory", "Agenda", "Contactele sincronizate de pe telefon.");
        section("EC_NR_data", "Microfon & echo", "Reducerea ecoului si a zgomotului in apeluri.");
        section("navigation", "Navigatie", "Rutare, limite de viteza si radare.");
        section("map", "Harta", "Afisarea hartii si activarea DRM.");
        section("TMC", "Trafic (TMC)", "Informatii de trafic prin RDS-TMC.");
        section("TMC_Auto", "Trafic automat", "Selectia automata a statiei de trafic.");
        section("display", "Afisaj", "Ecran, alerte, limba si teme grafice.");
        section("display_configuration", "Afisaj — configurare", "Culori, iluminare si mod zi/noapte.");
        section("audio", "Audio", "Volum, fader, Arkamys si iesiri audio.");
        section("clock", "Ceas", "Ora, fus orar si sincronizare GPS.");
        section("tuner", "Radio", "FM/AM, RDS si antene.");
        section("tuner_DAB", "Radio DAB", "Receptia digitala DAB/DAB+.");
        section("vehicle_configuration", "Vehicul", "Echipamente si functii ale masinii.");
        section("Air_conditioning", "Climatizare", "Configuratia instalatiei de climatizare.");
        section("AAS", "Camere & parcare", "Camere video si ajutor la parcare.");
        section("trip_computer", "Calculator de bord", "Consum, autonomie si pagini de bord.");
        section("drive", "Asistenti & notificari", "Functii de ajutor la condus.");
        section("general", "Limite & general", "Viteze limita si setari generale.");
        section("supervisor", "Sistem & vehicul", "VIN, limba si prioritati.");
        section("diag", "Diagnostic & telecodare", "Date de fabrica si telecodare.");
        section("upgrade", "Actualizare", "Setari pentru upgrade.");
        section("VAN", "Afișaj VAN/LVDS", "Semnalul afisajului si pre-emfaza LVDS.");
        section("keyboard", "Ventilator & tastatura", "Ventilator, FMUX si praguri.");
        section("USB", "USB media", "Stick USB conectat.");
        section("iPod", "iPod/iPhone", "Dispozitiv Apple conectat.");
        section("picture", "Poze & ecran", "Imagini de fundal si ecran de bun venit.");
        section("video", "Video", "Intrari video si camera de marsarier.");
        section("JKB", "Jukebox", "Muzica pe memoria interna.");
        section("menus", "Meniuri", "Setari de meniu.");
        section("Desktop_services", "Servicii desktop", "Ultima aplicatie folosita.");
        section("text_to_speech", "Ghidaj vocal", "Sinteza vocala pentru navigatie.");
        section("AUX", "AUX", "Sursa audio auxiliara.");
        section("BT_streaming", "Bluetooth audio", "Muzica prin Bluetooth (A2DP).");
        section("CDC", "CD changer", "Schimbatorul de CD-uri.");
        section("USB", "USB media", "Stick USB conectat.");
    }

    // ---------- catalog comercial: doar setari reale, nu stare interna ----------
    private static final Set<String> COMMERCIAL = new HashSet<>();
    static {
        String[] keys = {
                // Internet
                "internet.Web_active", "internet.PSA_portal_active", "internet.Smartapps",
                "internet.Wifi_active", "internet.Handbrake_consideration",
                "internet.Speed_Internet_Lock", "internet.URL_Welcome_Page",
                "internet.URL_Proxy", "internet.URL_PSA_portal",
                // Bluetooth
                "BT_data.m_activation", "BT_data.m_visibility", "BT_data.BT_device_name",
                "BT_data.m_sync_mode", "BT_data.m_passkey",
                // Navigatie
                "navigation.AvoidToll", "navigation.AvoidFerry", "navigation.DEMONSTRATION_MODE",
                "navigation.SinglePath", "navigation.SpeedLimit_Visual_Activation",
                "navigation.SpeedTrap_Alert_Visual_Activation", "navigation.SpeedTrap_Alert_Beep_Activation",
                "navigation.Diag_SpeedTrap_Activation", "navigation.Diag_SpeedLimit_Activation",
                "navigation.EcoCriteria", "navigation.MinTimeOrDist", "navigation.InfoTrafficUse",
                // Harta
                "map.MAP_COLOR", "map.MAP_ORIENT", "map.MAP_SCALE", "map.MAP_ZOOM_AUTO",
                // Trafic
                "TMC.Traffic_information", "TMC.TMC_TTS_Activation", "TMC.Range", "TMC.Filter_type",
                // Afisaj
                "display.External_Temperature", "display.Language_Unit",
                "display.Animations_Enabled", "display.Text_Scrolling_Enabled",
                "display_configuration.Auto_Day_Night_Mode", "display_configuration.Map_Colour_Mode",
                "display_configuration.Display_Color", "display_configuration.Default_Display_Color",
                // Ceas
                "clock.Clock_Display", "clock.Time_Zone", "clock.GPS_Slaved",
                // Audio
                "audio.Volume_limit", "audio.Fader", "audio.Bal", "audio.AVC",
                "audio.Arkamys_option", "audio.Audio_export_conf", "audio.STT_attenuation",
                "audio.Auxiliary_Input",
                // Radio
                "tuner.AM", "tuner.Country", "tuner.TA_mode", "tuner.AF_mode",
                "tuner.REG_mode", "tuner.PTY_mode", "tuner.Radio_Logo",
                "tuner_DAB.DAB", "tuner_DAB.DAB_announcements",
                // Vehicul
                "vehicle_configuration.Auto_Headlights", "vehicle_configuration.Auto_Rear_Wiper",
                "vehicle_configuration.Auto_Rear_View", "vehicle_configuration.Welcome_Lighting",
                "vehicle_configuration.Speed_Limiter_Stop", "vehicle_configuration.Remote_Doors_Locking",
                "vehicle_configuration.Boot_Perm_Locking", "vehicle_configuration.Driver_Welcome",
                "vehicle_configuration.Ambience_Lightning", "vehicle_configuration.Vehicle_Type",
                "vehicle_configuration.Bodywork_Type",
                // Climatizare
                "Air_conditioning.bizone_mix", "Air_conditioning.rear_clim_present",
                "Air_conditioning.AC_max_present", "Air_conditioning.AQS_present",
                "Air_conditioning.type_clim",
                // Camere
                "AAS.AAS_Front_Present", "AAS.AAS_Rear_Present", "AAS.AVR_Brightness",
                "AAS.AVR_Contrast", "AAS.AVR_Chroma", "AAS.AVR_Hue_ADV", "AAS.AVR_Picture_Template",
                // Calculator de bord
                "trip_computer.Trip_page_activation", "trip_computer.Trip_popup_activation",
                // Limite & general
                "general.Speed_Video", "general.Speed_Navigation", "general.Speed_Phone",
                "general.Speed_Radio", "general.Speed_AddressBook", "general.Speed_Data",
                "general.Speed_Help",
                // Imagini
                "picture.wallpaper_screen", "picture.welcome_screen",
                // Sistem
                "supervisor.Current_Language", "supervisor.VIN",
                // Oficial DiagBox
                "internet.Energy_type", "tuner.Antennas_number", "tuner.Antenna1_config",
                "tuner.Antenna2_config", "TMC_Auto.Favourite_TMC_SID",
                "Air_conditioning.air_recycling_present", "drive.stt_fct_present",
                "drive.cpk_fct_present", "tuner_DAB.DAB",
                "display.Harm_1", "display.Harm_2", "display.Harm_3",
                "display.Harm_4", "display.Harm_5", "display.Harm_6",
                "display_configuration.Display_Color",
                "drive.stt_push_present", "drive.cpk_push_present", "drive.aas_push_present",
                "drive.check_push_present", "drive.cafr_push_present", "drive.afil_push_present",
                "drive.rlvv_push_present", "drive.avp_push_present", "drive.artiv_push_present",
                "drive.xvv_push_present", "drive.maint_display_present",
                "audio.Audio_Config", "tuner_DAB.Antenna_config", "VAN.VMF_VCCF",
        };
        for (String k : keys) COMMERCIAL.add(k);
    }

    // Doar setarile documentate oficial (DiagBox) intra in partea comerciala; restul = debug.
    private static final Set<String> OFFICIAL = new HashSet<>();
    static {
        String[] keys = {
                "supervisor.VIN",
                "internet.Web_active", "internet.Energy_type",
                "BT_data.m_activation",
                "AAS.AAS_Front_Present", "AAS.AAS_Rear_Present",
                "navigation.SpeedLimit_Visual_Activation", "navigation.Diag_SpeedTrap_Activation",
                "display.External_Temperature", "display.Language_Unit", "display.Alerts_Present",
                "display.Matrix_Display", "display.LCD_Display", "display.JDA_Present",
                "trip_computer.Trip_page_activation", "trip_computer.Trip_popup_activation",
                "general.Speed_Video", "general.Speed_Navigation", "general.Speed_Phone",
                "general.Speed_Radio", "general.Speed_AddressBook", "general.Speed_Data",
                "general.Speed_Help", "internet.Speed_Internet_Lock",
                "display.Harm_1", "display.Harm_2", "display.Harm_3", "display.Harm_4",
                "display.Harm_5", "display.Harm_6",
                "clock.Clock_Display",
                "tuner.Country", "tuner.AM", "tuner.Antennas_number", "tuner.Antenna1_config",
                "tuner.Antenna2_config", "tuner.Radio_Logo",
                "tuner_DAB.DAB", "tuner_DAB.Antenna_config",
                "TMC_Auto.Favourite_TMC_SID",
                "audio.Fader", "audio.Audio_Config", "audio.Arkamys_option",
                "vehicle_configuration.Auto_Rear_Wiper", "vehicle_configuration.Ambience_Lightning",
                "vehicle_configuration.Welcome_Lighting", "vehicle_configuration.Adaptable_Lightning",
                "vehicle_configuration.Boot_Perm_Locking",
                "drive.cpk_fct_present", "drive.stt_fct_present", "drive.avp_fct_present",
                "drive.stt_push_present", "drive.cpk_push_present", "drive.aas_push_present",
                "drive.check_push_present", "drive.cafr_push_present", "drive.afil_push_present",
                "drive.perso_push_present", "drive.check_display_present", "drive.aas_display_present",
                "drive.rlvv_push_present", "drive.avp_push_present", "drive.artiv_push_present",
                "drive.xvv_push_present", "drive.maint_display_present",
                "display_configuration.Display_Color",
                "VAN.VMF_VCCF",
                "Air_conditioning.AC_max_present", "Air_conditioning.rear_clim_present",
                "Air_conditioning.mono_present", "Air_conditioning.air_recycling_present",
                "Air_conditioning.type_dist", "Air_conditioning.bizone_mix",
                "Air_conditioning.type_clim", "Air_conditioning.AQS_present",
                "diag.DAB_Activity_Threshold", "diag.Radio_Activity_Threshold",
        };
        for (String k : keys) OFFICIAL.add(k);
    }

    static boolean isCommercial(String section, String name) {
        return OFFICIAL.contains(section + "." + name);
    }

    // Sectiuni care tin stare/profiluri/media, nu configurare.
    private static final Set<String> DEV_SECTIONS = new HashSet<>(Arrays.asList(
            "phone", "repertory", "JKB", "USB", "iPod", "CDC", "BT_streaming",
            "AUX", "EC_NR_data", "Desktop_services", "upgrade", "video"));
    private static final Pattern STATE = Pattern.compile(
            "(Curr_|Current_|Last_|last_|_time$|Usage|Version|_PI$|\\.PI$|\\.LTN$|\\.SID$|" +
            "freq|Freq|memory|Memory|profile|Profile|T\\d+km_|TCheck_|TLastGuidance_|" +
            "Violation|Security|Telecoding|Free_byte|harm\\d+_|harmony|offset_area|3G_EEM|" +
            "Location|GUIDINPROGRESS|Altitude|GPS_Slaved|Keyboard_Current|Remaining_Attempts|" +
            "Password|Boot_flag|Boot_Repertory|bdaddress|_gain|attenuation|filter_taps|" +
            "hang_over|m_connected|device_state|Validity_Date|Src_)");
    private static final Pattern SOUND = Pattern.compile(
            "(Vol_|Volume|Bas_|Bass|Tre_|Treble|Loud|Equalizer|Fader|\\.Bal$)");

    /** Valoarea bruta tradusa in eticheta (ex. 3 -> "Automat / RFTA"). */
    static String friendlyRaw(String section, String name, String raw) {
        if (raw == null) return "";
        String r = raw.trim();
        String[][] opts = dropdown(section, name);
        if (opts != null) {
            for (String[] o : opts) if (o[1].equals(r)) return o[0];
        }
        if (r.equals("DA")) return "Activat";
        if (r.equals("NU")) return "Dezactivat";
        return raw;
    }

    /** Valoarea prietenoasa pentru lista (bool = Pornit/Oprit, enum = eticheta). */
    static String displayValue(Db.Setting s) {
        if (s == null) return "—";
        if (s.boolValue) return s.on ? "Activat" : "Dezactivat";
        String[][] opts = dropdown(s.section, s.name);
        if (opts != null) {
            String r = s.value == null ? "" : s.value.trim();
            for (String[] o : opts) if (o[1].equals(r)) return o[0];
        }
        return value(s);
    }

    /** Setarile care tin de configurare; restul (volum, profil, stare) se ascund. */
    static boolean isConfig(String section, String name) {
        String k = section + "." + name;
        if (OFFICIAL.contains(k)) return true;
        if (DEV_SECTIONS.contains(section)) return false;
        if (SOUND.matcher(k).find()) return false;
        if (STATE.matcher(k).find()) return false;
        return true;
    }

    /** Valori pentru dropdown (combo): fiecare rand = {eticheta afisata, valoare scrisa}. */
    static String[][] dropdown(String section, String name) {
        String k = section + "." + name;
        if (k.equals("clock.Time_Zone")) {
            String[][] a = new String[25][2];
            for (int i = 0; i < 25; i++) {
                a[i][0] = String.valueOf(i - 12);
                a[i][1] = String.valueOf(i - 12);
            }
            return a;
        }
        // Valori confirmate in firmware: sirul "CH/RF/RFT/RFTA" (type_clim = 0..3)
        if (k.equals("Air_conditioning.type_clim")) {
            return new String[][]{
                    {"Fara climatizare / CH (0)", "0"},
                    {"Climatizare simpla / RF (1)", "1"},
                    {"Climatizare manuala / RFT (2)", "2"},
                    {"Climatizare automata / RFTA (3)", "3"},
            };
        }
        // Preluate din telecodarea PSA (RT6/NAC) - verifica dupa scriere
        if (k.equals("supervisor.Current_Language")) {
            return new String[][]{
                    {"Franceza (0)", "0"}, {"Engleza (1)", "1"}, {"Germana (2)", "2"},
                    {"Spaniola (3)", "3"}, {"Italiana (4)", "4"}, {"Portugheza (5)", "5"},
            };
        }
        if (k.equals("tuner.Country")) {
            return new String[][]{
                    {"Europa (0)", "0"}, {"Japonia (1)", "1"}, {"America de Sud (2)", "2"},
                    {"Asia / China (3)", "3"}, {"Arabia (4)", "4"}, {"SUA (5)", "5"},
                    {"Coreea (6)", "6"}, {"Canada (7)", "7"},
            };
        }
        // Oficial DiagBox: energia vehiculului
        if (k.equals("internet.Energy_type")) {
            return new String[][]{
                    {"Benzina (0)", "0"}, {"Diesel (1)", "1"},
                    {"Benzina + baterie (2)", "2"}, {"Diesel + baterie (3)", "3"},
            };
        }
        if (k.equals("tuner_DAB.DAB")) {
            return new String[][]{
                    {"Dezactivat - radio analog (0)", "0"},
                    {"Activat - radio digital (1)", "1"},
            };
        }
        if (k.equals("tuner.Antennas_number")) {
            return new String[][]{
                    {"1 antena (fara plafon panoramic)", "1"},
                    {"2 antene (cu plafon panoramic)", "2"},
            };
        }
        return null;
    }

    private static String labelSpeed(String k) {
        if (k.equals("Speed_Video")) return "Limita video (km/h)";
        if (k.equals("Speed_Navigation")) return "Limita navigatie (km/h)";
        if (k.equals("Speed_Phone")) return "Limita telefon (km/h)";
        if (k.equals("Speed_Radio")) return "Limita radio (km/h)";
        if (k.equals("Speed_AddressBook")) return "Limita agenda (km/h)";
        if (k.equals("Speed_Data")) return "Limita date (km/h)";
        if (k.equals("Speed_Help")) return "Limita ajutor (km/h)";
        return k;
    }

    private static void section(String id, String title, String help) {
        SECTION.put(id, title);
        SECTION_HELP.put(id, help);
    }

    static String label(String section, String name) {
        String v = LABEL.get(section + "." + name);
        if (v != null) return v;
        return humanize(name);
    }

    static boolean hasLabel(String section, String name) {
        return LABEL.containsKey(section + "." + name);
    }

    static String help(String section, String name, String dictHelp) {
        String v = HELP.get(section + "." + name);
        if (v != null && !v.isEmpty()) return v;
        if (dictHelp != null && !dictHelp.isEmpty()) return dictHelp;
        String s = SECTION_HELP.get(section);
        return s == null ? "" : s;
    }

    static String sectionTitle(String section) {
        String v = SECTION.get(section);
        return v == null ? humanize(section) : v;
    }

    static String sectionHelp(String section) {
        String v = SECTION_HELP.get(section);
        return v == null ? "" : v;
    }

    static String possible(Db.Setting s) {
        if (s == null) return "—";
        if (s.name.equals("VIN")) return "17 intregi ASCII (coduri de caracter)";
        if (s.name.equals("Vin_crypted")) return "Blob criptat RSA (256 B)";
        if (isBinary(s)) return "Activat / Dezactivat (1 / 0)";
        if (s.type == 4) return "Text liber";
        if (s.type == 5) return "Date binare (blob)";
        if (s.type == 3) return "Numar zecimal";
        if (s.type == 2) return "Activat / Dezactivat (1 / 0)";
        String n = s.name;
        if (n.contains("Speed_")) return "0 ... 255 km/h (0 = dezactivat, dupa caz)";
        if (n.equals("AVR_Brightness") || n.equals("AVR_Contrast") || n.equals("AVR_Chroma")
                || n.equals("AVR_Hue_ADV") || n.equals("AVR_Brightness_ADV") || n.equals("AVR_Contrast_ADV")
                || n.equals("AVR_Chroma_ADV")) return "0 ... 255";
        if (n.equals("Volume_limit") || n.equals("Volume_Curves")) return "Cod / nivel intern (0 ... 100)";
        if (n.equals("Country")) return "Cod de tara (0 ... N)";
        if (n.equals("Vehicle_Type") || n.equals("type_clim") || n.equals("Energy_type")
                || n.equals("Bodywork_Type")) return "Cod intern (vezi telecodarea)";
        if (n.equals("Time_Zone")) return "Offset fus orar (ore)";
        if (n.equals("Range")) return "0 ... 255 km";
        return "Numar intreg";
    }

    static String risk(Db.Setting s) {
        if (s == null) return "Necunoscut";
        if (s.section.equals("diag") || s.name.equals("Vin_crypted")
                || (s.section.equals("supervisor") && s.name.equals("VIN"))
                || (s.section.equals("map") && s.name.equals("DRM"))) return "Protejat";
        if (s.db.equals("up_user") || s.db.equals("up_user_hmi")) return "Sigur (preferinta)";
        if (s.db.equals("up_common")) return "Atentie (stare comuna)";
        if (s.db.equals("up_config")) return "Atentie (config/telecodare)";
        if (s.db.equals("import")) return "Fisier importat";
        return "Necunoscut";
    }

    static String recommendation(Db.Setting s) {
        if (s == null) return "";
        String k = s.section + "." + s.name;
        if (k.equals("internet.Wifi_active"))
            return "Porneste doar daca ai un dongle USB compatibil (Linksys WUSB54 / RT73). Altfel lasa Oprit.";
        if (k.equals("internet.Smartapps"))
            return "Porneste doar pentru PEUGEOT CONNECT APPS; serverul PSA pare indisponibil. Testeaza cu PAN.";
        if (k.equals("internet.PSA_portal_active"))
            return "Portalul local PSA; util doar daca vrei pagina de start a unitatii.";
        if (k.equals("internet.Web_active"))
            return "Browserul unitatii; fara el nu se deschide Internet.";
        if (k.equals("BT_data.m_activation") || k.equals("BT_data.bt_bluetoothIsOn"))
            return "Pastreaza Pornit pentru telefon/PAN.";
        if (k.equals("supervisor.VIN"))
            return "Nu se modifica manual. Se scrie doar cu SetUncryptedVIN (si Vin_crypted).";
        if (k.equals("map.DRM"))
            return "Nu se modifica; activeaza harta prin licenta.";
        if (s.db.equals("up_config") && s.section.equals("vehicle_configuration"))
            return "Telecodare/echipare vehicul; nu schimba fara procedura oficiala.";
        if (s.db.equals("up_config") && s.section.equals("diag"))
            return "Date de diagnostic/telecodare; nu se editeaza manual.";
        return "";
    }

    static String related(Db.Setting s) {
        if (s == null) return "";
        String k = s.section + "." + s.name;
        switch (k) {
            case "internet.Smartapps":
                return "config_options.SW_OPTION_SMARTAPPS\nup_user.internet.smartapps_service_active\nup_user.internet.smartapps_positioning_active";
            case "internet.Web_active":
                return "config_options.SW_OPTION_INTERNET";
            case "internet.Wifi_active":
                return "connectivity.devices (USB WiFi, type 1)\nconnectivity.wifi (SSID/parola/DHCP)";
            case "internet.PSA_portal_active":
                return "internet.URL_PSA_portal";
            case "BT_data.m_activation":
                return "up_common.BT_data.bt_bluetoothIsOn\nconfig_options.SW_OPTION_BT";
            case "BT_data.m_visibility":
                return "up_common.BT_data.bt_visibilityIsOn";
            case "supervisor.VIN":
                return "up_config.diag.Vin_crypted\nVIN pe CAN (MSG_VIN_VIS)";
            case "supervisor.Keyboard_Current_Language":
                return "up_user_hmi.supervisor.Keyboard_Current_Language";
            case "display_configuration.Display_Color":
                return "up_common.display_configuration.Display_Color";
            case "map.DRM":
                return "Licenta /Licence\nconfig_options.SW_OPTION_*";
            default:
                return "";
        }
    }

    static String value(Db.Setting s) {        if (s == null) return "—";
        if (isBinary(s)) return isOn(s) ? "Activat" : "Dezactivat";
        String v = s.value;
        if (v == null || v.isEmpty()) return "—";
        if (s.name.startsWith("Speed_") || s.name.contains("Speed_")) {
            if (v.matches("-?\\d+")) return v + " km/h";
        }
        if (s.name.equals("AVR_Brightness") || s.name.equals("AVR_Contrast")
                || s.name.equals("AVR_Chroma") || s.name.equals("AVR_Hue_ADV")) {
            if (v.matches("-?\\d+")) return v + " / 255";
        }
        if (s.name.equals("Range") && v.matches("-?\\d+")) return v + " km";
        return v;
    }

    /** Setari care sunt logic da/nu, chiar daca baza le tine ca intreg. */
    static boolean isBinary(Db.Setting s) {
        if (s == null) return false;
        if (s.boolValue) return true;
        if (s.type != 1) return false;
        String n = s.name;
        return n.equals("m_activation") || n.equals("m_visibility") || n.equals("m_connected")
                || n.equals("bt_bluetoothIsOn") || n.equals("bt_visibilityIsOn");
    }

    static boolean isOn(Db.Setting s) {
        if (s == null) return false;
        if (s.boolValue) return s.on;
        try { return Integer.parseInt(s.value.trim()) != 0; } catch (Exception e) { return false; }
    }

    static String humanize(String s) {
        if (s == null || s.isEmpty()) return "";
        String t = s.replace('_', ' ')
                .replaceAll("([a-z0-9])([A-Z])", "$1 $2")
                .replaceAll("\\s+", " ")
                .trim();
        if (t.isEmpty()) return s;
        if (t.length() == 1) return t.toUpperCase();
        return Character.toUpperCase(t.charAt(0)) + t.substring(1);
    }
}
