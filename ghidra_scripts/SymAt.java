//Print symbols at given addresses (hex args).
//@category SMEG
import ghidra.app.script.GhidraScript;
import ghidra.program.model.address.Address;
import ghidra.program.model.symbol.Symbol;
public class SymAt extends GhidraScript {
    @Override
    protected void run() throws Exception {
        for (String h : getScriptArgs()) {
            Address a = currentProgram.getAddressFactory().getDefaultAddressSpace().getAddress(Long.parseLong(h, 16));
            Symbol s = currentProgram.getSymbolTable().getPrimarySymbol(a);
            println(h + " -> " + (s == null ? "?" : s.getName(true) + " type=" + s.getSymbolType()));
            ghidra.program.model.listing.Data d = currentProgram.getListing().getDataAt(a);
            if (d != null) println("   data: " + d.getValue());
        }
    }
}
