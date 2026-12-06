//Find data xrefs to a fixed list of string addresses, then decompile every referencing function.
//@category SMEG
import ghidra.app.decompiler.DecompInterface;
import ghidra.app.decompiler.DecompileResults;
import ghidra.app.script.GhidraScript;
import ghidra.program.model.address.Address;
import ghidra.program.model.listing.Function;
import ghidra.program.model.symbol.Reference;
import ghidra.program.model.symbol.ReferenceIterator;
import ghidra.util.task.ConsoleTaskMonitor;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.util.LinkedHashSet;
import java.util.Set;

public class FindXrefsAndDecompile extends GhidraScript {

    // Addresses of interesting strings found via raw byte search (hex, no 0x prefix).
    static final String[] TARGET_STR_ADDRS = new String[] {
        "0206ec5c", // ANDROID::UnregisterEventsSPP
        "0206ec9c", // ANDROID::DisconnectSPP
        "0206ecb4", // ANDROID::ReceiveDataSPP
        "0206eccc", // ANDROID::SendDataSPP
        "0206ed88", // ANDROID::RegisterEventsSPP
        "0206edc0", // ANDROID::ConnectSPP
        "022e3efc", // DBUS_GetWifiMACAddress
        "022e4030", // DBUS_UpdateWifiNetworksList
        "022e40e0", // DBUS_SetWifiProfile
        "022e4110", // DBUS_GetWifiConnectionState
        "022e4168", // DBUS_EnableWifiConnection
    };

    @Override
    protected void run() throws Exception {
        String outDir = "C:\\Users\\user\\smeg\\analysis_out";
        new File(outDir).mkdirs();
        File outFile = new File(outDir, "android_wifi_xrefs.decompiled.c");

        DecompInterface decomp = new DecompInterface();
        decomp.openProgram(currentProgram);
        decomp.setSimplificationStyle("decompile");

        Set<Function> funcsToDecompile = new LinkedHashSet<>();

        try (PrintWriter pw = new PrintWriter(new FileWriter(outFile))) {
            for (String hexAddr : TARGET_STR_ADDRS) {
                Address strAddr = currentProgram.getAddressFactory().getDefaultAddressSpace().getAddress(Long.parseLong(hexAddr, 16));
                pw.println("// ===== STRING @ " + strAddr + " =====");
                ReferenceIterator refs = currentProgram.getReferenceManager().getReferencesTo(strAddr);
                int count = 0;
                while (refs.hasNext()) {
                    Reference ref = refs.next();
                    Address fromAddr = ref.getFromAddress();
                    Function f = currentProgram.getFunctionManager().getFunctionContaining(fromAddr);
                    if (f != null) {
                        pw.println("//   referenced from " + fromAddr + " inside function " + f.getName() + " @ " + f.getEntryPoint());
                        funcsToDecompile.add(f);
                    } else {
                        pw.println("//   referenced from " + fromAddr + " (no containing function)");
                    }
                    count++;
                }
                pw.println("//   total refs: " + count);
                pw.println();
            }

            pw.println("// ================================================================");
            pw.println("// DECOMPILING " + funcsToDecompile.size() + " REFERENCING FUNCTIONS");
            pw.println("// ================================================================");
            pw.println();

            for (Function f : funcsToDecompile) {
                pw.println("// =============================================================");
                pw.println("// FUNCTION: " + f.getName() + "  @ " + f.getEntryPoint());
                pw.println("// =============================================================");
                try {
                    DecompileResults res = decomp.decompileFunction(f, 60, new ConsoleTaskMonitor());
                    if (res != null && res.decompileCompleted()) {
                        pw.println(res.getDecompiledFunction().getC());
                    } else {
                        pw.println("// DECOMPILE FAILED: " + (res != null ? res.getErrorMessage() : "null result"));
                    }
                } catch (Exception e) {
                    pw.println("// EXCEPTION during decompile: " + e);
                }
                pw.println();
            }
        }
        decomp.dispose();

        println("Wrote xref+decompile dump to: " + outFile.getAbsolutePath());
    }
}
