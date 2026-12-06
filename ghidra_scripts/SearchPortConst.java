//Search constants (default 20000) and strings containing it, with containing function.
//@category SMEG
import ghidra.app.script.GhidraScript;
import ghidra.program.model.listing.*;
import ghidra.program.model.scalar.Scalar;

public class SearchPortConst extends GhidraScript {
    @Override
    protected void run() throws Exception {
        long target = 20000;
        String[] args = getScriptArgs();
        if (args.length > 0) {
            try { target = Long.decode(args[0]); } catch (Exception e) { }
        }
        println("=== " + currentProgram.getName() + " searching " + target);
        InstructionIterator it = currentProgram.getListing().getInstructions(true);
        int n = 0;
        while (it.hasNext() && !monitor.isCancelled()) {
            Instruction ins = it.next();
            for (int i = 0; i < ins.getNumOperands(); i++) {
                Object[] objs = ins.getOpObjects(i);
                for (Object o : objs) {
                    if (o instanceof Scalar) {
                        long v = ((Scalar) o).getUnsignedValue();
                        if (v == target) {
                            Function f = getFunctionContaining(ins.getAddress());
                            println("HIT " + ins.getAddress() + " | " + ins
                                    + " | " + (f == null ? "?" : f.getName() + "@" + f.getEntryPoint()));
                            n++;
                        }
                    }
                }
            }
        }
        println("hits=" + n);

        DataIterator di = currentProgram.getListing().getDefinedData(true);
        while (di.hasNext() && !monitor.isCancelled()) {
            Data d = di.next();
            try {
                if (d.hasStringValue()) {
                    Object val = d.getValue();
                    if (val != null && val.toString().contains(Long.toString(target))) {
                        println("STR " + d.getAddress() + " | " + val);
                    }
                }
            } catch (Exception e) { }
        }
        println("done");
    }
}
