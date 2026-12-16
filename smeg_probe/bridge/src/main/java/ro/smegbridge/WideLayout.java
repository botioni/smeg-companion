package ro.smegbridge;

/** Layout lat al paginii unit (panoul incepe la x=8, ocupa si zona butonului din stanga). */
final class WideLayout {
    private WideLayout() { }

    private static final String[][] R = {
        {"#w{position:absolute;left:56px;top:62px;width:734px", "#w{position:absolute;left:8px;top:62px;width:782px"},
        {"style=\"left:0;top:0;width:732px;height:60px\"", "style=\"left:0;top:0;width:780px;height:60px\""},
        {"left:722px;top:388px;width:10px", "left:770px;top:388px;width:10px"},
        {"left:534px;top:0;width:120px;height:62px", "left:582px;top:0;width:120px;height:62px"},
        {"#bat{position:absolute;left:696px", "#bat{position:absolute;left:744px"},
        {"#bn{position:absolute;left:704px", "#bn{position:absolute;left:752px"},
        {"id=\"s1\" style=\"left:654px", "id=\"s1\" style=\"left:702px"},
        {"id=\"s2\" style=\"left:663px", "id=\"s2\" style=\"left:711px"},
        {"id=\"s3\" style=\"left:672px", "id=\"s3\" style=\"left:720px"},
        {"id=\"s4\" style=\"left:681px", "id=\"s4\" style=\"left:729px"},
        {"id=\"xb\" class=\"xx\" style=\"left:594px", "id=\"xb\" class=\"xx\" style=\"left:642px"},
        {"style=\"left:0;top:68px;width:426px;height:332px\"", "style=\"left:0;top:68px;width:474px;height:332px\""},
        {"#sp{position:absolute;left:0;top:56px;width:424px", "#sp{position:absolute;left:0;top:56px;width:472px"},
        {"left:0;width:426px;text-align:center;top:194px", "left:0;width:474px;text-align:center;top:194px"},
        {"left:213px;top:241px;height:90px", "left:237px;top:241px;height:90px"},
        {"id=\"tb1\" class=\"g gs tb\" style=\"left:434px", "id=\"tb1\" class=\"g gs tb\" style=\"left:482px"},
        {"id=\"tb2\" class=\"g tb\" style=\"left:587px", "id=\"tb2\" class=\"g tb\" style=\"left:635px"},
        {"class=\"p\" style=\"left:434px;top:116px", "class=\"p\" style=\"left:482px;top:116px"},
        {"id=\"au\" style=\"position:absolute;right:262px", "id=\"au\" style=\"position:absolute;right:286px"},
        {"left:166px;top:299px;width:44px", "left:190px;top:299px;width:44px"},
        {"left:84px;top:247px;font-size:14px", "left:108px;top:247px;font-size:14px"},
        {"class=\"ic i5\" style=\"left:224px;top:281px\"", "class=\"ic i5\" style=\"left:248px;top:281px\""},
        {"left:264px;top:247px;font-size:14px", "left:288px;top:247px;font-size:14px"},
        {"left:364px;top:299px;width:48px", "left:412px;top:299px;width:48px"}
    };

    static String apply(String html) {
        for (String[] r : R) html = html.replace(r[0], r[1]);
        return html.replaceAll("var LEFTP=\\d+;", "var LEFTP=8;");
    }
}
