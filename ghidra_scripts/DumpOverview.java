//Dump functions, symbols, strings and memory map for the current program to a text file.
//@category SMEG
import ghidra.app.script.GhidraScript;
import ghidra.program.model.listing.Function;
import ghidra.program.model.listing.FunctionIterator;
import ghidra.program.model.mem.MemoryBlock;
import ghidra.program.model.symbol.Symbol;
import ghidra.program.model.symbol.SymbolIterator;
import ghidra.program.model.symbol.SymbolTable;
import ghidra.program.model.listing.Data;
import ghidra.program.model.listing.DataIterator;
import ghidra.program.model.listing.Listing;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;

public class DumpOverview extends GhidraScript {

    @Override
    protected void run() throws Exception {
        String progName = currentProgram.getName();
        String outDir = "C:\\Users\\user\\smeg\\analysis_out";
        new File(outDir).mkdirs();
        String safeName = progName.replaceAll("[^a-zA-Z0-9._-]", "_");
        File outFile = new File(outDir, safeName + ".overview.txt");

        try (PrintWriter pw = new PrintWriter(new FileWriter(outFile))) {
            pw.println("=== PROGRAM: " + progName + " ===");
            pw.println("Language: " + currentProgram.getLanguage().getLanguageID());
            pw.println("Image base: " + currentProgram.getImageBase());
            pw.println("Executable format: " + currentProgram.getExecutableFormat());
            pw.println();

            pw.println("=== MEMORY BLOCKS ===");
            for (MemoryBlock b : currentProgram.getMemory().getBlocks()) {
                pw.printf("%-20s start=%-12s end=%-12s size=0x%-10x perms=%s%s%s%n",
                    b.getName(), b.getStart(), b.getEnd(), b.getSize(),
                    b.isRead() ? "r" : "-", b.isWrite() ? "w" : "-", b.isExecute() ? "x" : "-");
            }
            pw.println();

            pw.println("=== FUNCTIONS (" + currentProgram.getFunctionManager().getFunctionCount() + ") ===");
            FunctionIterator fi = currentProgram.getFunctionManager().getFunctions(true);
            int fcount = 0;
            while (fi.hasNext() && fcount < 5000) {
                Function f = fi.next();
                pw.printf("%-12s %-60s params=%d thunk=%b external=%b%n",
                    f.getEntryPoint(), f.getName(), f.getParameterCount(), f.isThunk(), f.isExternal());
                fcount++;
            }
            pw.println();

            pw.println("=== DEFINED STRINGS (first 3000) ===");
            Listing listing = currentProgram.getListing();
            DataIterator di = listing.getDefinedData(true);
            int scount = 0;
            while (di.hasNext() && scount < 3000) {
                Data d = di.next();
                if (!d.hasStringValue()) continue;
                String val;
                try {
                    val = d.getDefaultValueRepresentation();
                } catch (Exception e) {
                    val = "<err>";
                }
                pw.printf("%-12s %s%n", d.getAddress(), val);
                scount++;
            }
            pw.println();

            pw.println("=== SYMBOL TABLE (non-default, first 5000) ===");
            SymbolTable st = currentProgram.getSymbolTable();
            SymbolIterator si = st.getAllSymbols(false);
            int symcount = 0;
            while (si.hasNext() && symcount < 5000) {
                Symbol s = si.next();
                pw.printf("%-12s %-50s %s%n", s.getAddress(), s.getName(), s.getSymbolType());
                symcount++;
            }
        }

        println("Wrote overview to: " + outFile.getAbsolutePath());
    }
}
