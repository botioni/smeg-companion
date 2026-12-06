//Find strings referencing map file extensions (.DEG/.POI/.DRL/.DPL/.DST/.LZW/.TOP) and decompile referencing functions.
//@category SMEG
import ghidra.app.decompiler.DecompInterface;
import ghidra.app.decompiler.DecompileResults;
import ghidra.app.script.GhidraScript;
import ghidra.program.model.address.Address;
import ghidra.program.model.listing.Data;
import ghidra.program.model.listing.DataIterator;
import ghidra.program.model.listing.Function;
import ghidra.program.model.mem.Memory;
import ghidra.program.model.mem.MemoryBlock;
import ghidra.program.model.symbol.Reference;
import ghidra.program.model.symbol.ReferenceIterator;
import ghidra.util.task.ConsoleTaskMonitor;

import java.io.File;
import java.io.PrintWriter;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class FindMapParsers extends GhidraScript {

    static final String[] KEYWORDS = new String[] {
        ".DEG", ".POI", ".DRL", ".DPL", ".DST", ".LZW", ".TOP", ".LET", ".CAT", ".IND"
    };

    @Override
    protected void run() throws Exception {
        String outDir = "C:\\Users\\user\\smeg\\analysis_out";
        new File(outDir).mkdirs();
        File outFile = new File(outDir, "map_parser_strings.txt");
        File outFile2 = new File(outDir, "map_parser_decompiled.c");

        Memory mem = currentProgram.getMemory();
        Pattern asciiPat = Pattern.compile("[ -~]{3,}");

        Set<Address> stringAddrs = new LinkedHashSet<>();

        try (PrintWriter pw = new PrintWriter(outFile)) {
            for (MemoryBlock block : mem.getBlocks()) {
                if (!block.isInitialized()) continue;
                byte[] bytes;
                try {
                    bytes = new byte[(int) block.getSize()];
                    block.getBytes(block.getStart(), bytes);
                } catch (Exception e) {
                    continue;
                }
                String text = new String(bytes, "ISO-8859-1");
                Matcher m = asciiPat.matcher(text);
                while (m.find()) {
                    String s = m.group();
                    for (String kw : KEYWORDS) {
                        if (s.contains(kw)) {
                            long off = m.start();
                            Address addr = block.getStart().add(off);
                            pw.println(addr + "  " + s);
                            stringAddrs.add(addr);
                            break;
                        }
                    }
                }
            }
        }
        println("Found " + stringAddrs.size() + " candidate strings, wrote to " + outFile.getAbsolutePath());

        // Now find references to each string address (and nearby, since string may not start exactly at a Data boundary)
        DecompInterface decomp = new DecompInterface();
        decomp.openProgram(currentProgram);
        decomp.setSimplificationStyle("decompile");

        Set<Function> funcs = new LinkedHashSet<>();
        try (PrintWriter pw = new PrintWriter(outFile2)) {
            for (Address strAddr : stringAddrs) {
                ReferenceIterator refs = currentProgram.getReferenceManager().getReferencesTo(strAddr);
                int count = 0;
                while (refs.hasNext()) {
                    Reference ref = refs.next();
                    Address fromAddr = ref.getFromAddress();
                    Function f = currentProgram.getFunctionManager().getFunctionContaining(fromAddr);
                    if (f != null) {
                        funcs.add(f);
                    }
                    count++;
                }
                pw.println("// STRING @ " + strAddr + " refs=" + count);
            }
            pw.println();
            pw.println("// TOTAL FUNCTIONS TO DECOMPILE: " + funcs.size());
            for (Function f : funcs) {
                pw.println("// ===== FUNCTION " + f.getName() + " @ " + f.getEntryPoint() + " =====");
                try {
                    DecompileResults res = decomp.decompileFunction(f, 60, new ConsoleTaskMonitor());
                    if (res != null && res.decompileCompleted()) {
                        pw.println(res.getDecompiledFunction().getC());
                    } else {
                        pw.println("// DECOMPILE FAILED");
                    }
                } catch (Exception e) {
                    pw.println("// EXCEPTION: " + e);
                }
            }
        }
        decomp.dispose();
        println("Wrote decompiled functions to " + outFile2.getAbsolutePath());
    }
}
