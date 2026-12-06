//Decompile a fixed list of target functions (by name) in the current program and dump pseudo-C.
//@category SMEG
import ghidra.app.decompiler.DecompInterface;
import ghidra.app.decompiler.DecompileResults;
import ghidra.app.script.GhidraScript;
import ghidra.program.model.listing.Function;
import ghidra.program.model.listing.FunctionIterator;
import ghidra.util.task.ConsoleTaskMonitor;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public class DecompileTargets2 extends GhidraScript {

    static final Set<String> TARGETS = new HashSet<>(Arrays.asList(
        "WriteNANDBigQuick",
        "VerifyNANDBigQuick",
        "ReadBigHarmonyPreHeader",
        "ReadBigHarmonyBigHeader",
        "ReadBigHarmonyHeader",
        "ReadBigHarmony",
        "GetHeaderHarmony",
        "FillStructHeaderHarmony",
        "GetHarmonyOffset",
        "CheckBigHarmony"
    ));

    @Override
    protected void run() throws Exception {
        String progName = currentProgram.getName();
        String outDir = "C:\\Users\\user\\smeg\\analysis_out";
        new File(outDir).mkdirs();
        String safeName = progName.replaceAll("[^a-zA-Z0-9._-]", "_");
        File outFile = new File(outDir, safeName + ".bigquick.decompiled.c");

        DecompInterface decomp = new DecompInterface();
        decomp.openProgram(currentProgram);
        decomp.setSimplificationStyle("decompile");

        try (PrintWriter pw = new PrintWriter(new FileWriter(outFile))) {
            FunctionIterator fi = currentProgram.getFunctionManager().getFunctions(true);
            int found = 0;
            while (fi.hasNext()) {
                Function f = fi.next();
                if (!TARGETS.contains(f.getName())) {
                    continue;
                }
                found++;
                pw.println("// =============================================================");
                pw.println("// FUNCTION: " + f.getName() + "  @ " + f.getEntryPoint());
                pw.println("// =============================================================");
                try {
                    DecompileResults res = decomp.decompileFunction(f, 60, new ConsoleTaskMonitor());
                    if (res != null && res.decompileCompleted()) {
                        pw.println(res.getDecompiledFunction().getC());
                    } else {
                        pw.println("// DECOMPILE FAILED: " +
                            (res != null ? res.getErrorMessage() : "null result"));
                    }
                } catch (Exception e) {
                    pw.println("// EXCEPTION during decompile: " + e);
                }
                pw.println();
            }
            pw.println("// Total target functions found and attempted: " + found);
        }
        decomp.dispose();

        println("Wrote decompilation to: " + outFile.getAbsolutePath());
    }
}
