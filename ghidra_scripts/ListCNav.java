//List strings containing C_NAV:: with referencing function entry addresses.
//@category SMEG
import ghidra.app.script.GhidraScript;
import ghidra.program.model.address.Address;
import ghidra.program.model.listing.Function;
import ghidra.program.model.mem.Memory;
import ghidra.program.model.mem.MemoryBlock;
import ghidra.program.model.symbol.Reference;
import ghidra.program.model.symbol.ReferenceIterator;

import java.io.File;
import java.io.PrintWriter;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ListCNav extends GhidraScript {
    @Override
    protected void run() throws Exception {
        File out = new File("C:\\Users\\user\\smeg\\analysis_out\\cnav_strings.txt");
        Memory mem = currentProgram.getMemory();
        Pattern p = Pattern.compile("[ -~]{6,}");
        try (PrintWriter pw = new PrintWriter(out)) {
            for (MemoryBlock block : mem.getBlocks()) {
                if (!block.isInitialized()) continue;
                byte[] b = new byte[(int) block.getSize()];
                try { block.getBytes(block.getStart(), b); } catch (Exception ex) { continue; }
                Matcher m = p.matcher(new String(b, "ISO-8859-1"));
                while (m.find()) {
                    String s = m.group();
                    if (s.contains("C_NAV") || s.contains("Get_info") || s.contains("UTM") || s.contains("Geo ") || s.contains("MapDB") || s.contains("DB is")) {
                        Address a = block.getStart().add(m.start());
                        Set<String> fl = new LinkedHashSet<>();
                        ReferenceIterator it = currentProgram.getReferenceManager().getReferencesTo(a);
                        while (it.hasNext()) {
                            Reference r = it.next();
                            Function f = currentProgram.getFunctionManager().getFunctionContaining(r.getFromAddress());
                            if (f != null) fl.add(f.getEntryPoint().toString());
                        }
                        String t = s.length() > 110 ? s.substring(0, 110) : s;
                        pw.println(a + " " + t.replace('\n', ' ') + " -> " + fl);
                    }
                }
            }
        }
        println("done");
    }
}
