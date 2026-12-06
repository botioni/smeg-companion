//Dump composite data types matching a substring. Args: substring [max]
//@category SMEG
import ghidra.app.script.GhidraScript;
import ghidra.program.model.data.*;

import java.io.File;
import java.io.PrintWriter;
import java.util.*;

public class DumpTypes extends GhidraScript {
    @Override
    protected void run() throws Exception {
        String[] args = getScriptArgs();
        String needle = args.length > 0 ? args[0] : "POI";
        int max = args.length > 1 ? Integer.parseInt(args[1]) : 40;
        File out = new File("C:\\Users\\user\\smeg\\analysis_out\\types_" + needle.replaceAll("[^A-Za-z0-9]", "_") + ".txt");
        DataTypeManager dtm = currentProgram.getDataTypeManager();
        try (PrintWriter pw = new PrintWriter(out)) {
            int n = 0;
            Iterator<DataType> it = dtm.getAllDataTypes();
            while (it.hasNext() && n < max) {
                DataType dt = it.next();
                if (!(dt instanceof Composite)) continue;
                String nm = dt.getName();
                if (!nm.toUpperCase().contains(needle.toUpperCase())) continue;
                Composite c = (Composite) dt;
                pw.println("===== " + nm + " size=" + c.getLength() + " path=" + c.getPathName());
                for (DataTypeComponent comp : c.getComponents()) {
                    pw.println(String.format("  +0x%03x %-28s %s", comp.getOffset(),
                            comp.getDataType().getName(), comp.getFieldName()));
                }
                n++;
            }
            pw.println("// total printed " + n);
        }
    }
}
