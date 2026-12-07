        LinearLayout pan = Ui.card(app);
        pan.addView(Ui.title(app, "Internet unitate: PAN prioritar"));
        pan.addView(Ui.text(app, "Unitatea incearca intai Bluetooth DUN (modem) si abia apoi PAN "
                + "(internetul telefonului), de aceea trebuie sa alegi manual. Citim si scriem direct "
                + "tabelul devices din baza connectivity (isqlite, prin telnet).", 11.5f, Ui.MUTED, false));
        panText = Ui.text(app, "Apasa Citeste ca sa vezi valorile din unitate.", 12.5f, Ui.TEXT, false);
        pan.addView(panText);
        TextView panRead = Ui.buttonSoft(app, "Citeste valorile din unitate", this::readPan);
        LinearLayout.LayoutParams pe = new LinearLayout.LayoutParams(-1, -2);
        pe.setMargins(0, Ui.dp(app, 8), 0, 0);
        panRead.setLayoutParams(pe);
        pan.addView(panRead);
        TextView panSet = Ui.buttonSoft(app, "Pune PAN primul (prioritate 0)", () -> confirmPan(true));
        LinearLayout.LayoutParams pa = new LinearLayout.LayoutParams(-1, -2);
        pa.setMargins(0, Ui.dp(app, 8), 0, 0);
        panSet.setLayoutParams(pa);
        pan.addView(panSet);
        TextView panBack = Ui.buttonSoft(app, "Revino: DUN primul (ca inainte)", () -> confirmPan(false));
        LinearLayout.LayoutParams pr = new LinearLayout.LayoutParams(-1, -2);
        pr.setMargins(0, Ui.dp(app, 8), 0, 0);
        panBack.setLayoutParams(pr);
        pan.addView(panBack);
        box.addView(pan);

