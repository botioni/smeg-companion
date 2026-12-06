//List symbols whose name contains argument.
//@category SMEG
import ghidra.app.script.GhidraScript;
import ghidra.program.model.symbol.Symbol;
import ghidra.program.model.symbol.SymbolIterator;
public class FindSyms extends GhidraScript {
    public void run() throws Exception {
        String pat = getScriptArgs()[0].toLowerCase();
        SymbolIterator it = currentProgram.getSymbolTable().getAllSymbols(true);
        while (it.hasNext()) {
            Symbol s = it.next();
            if (s.getName().toLowerCase().contains(pat))
                println(s.getName() + " @ " + s.getAddress() + " " + s.getSymbolType());
        }
    }
}
