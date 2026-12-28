package black.libcore.io;


import com.silospace.reflection.annotation.BClassName;
import com.silospace.reflection.annotation.BStaticField;

@BClassName("libcore.io.Libcore")
public interface Libcore {
    @BStaticField
    Object os();
}
