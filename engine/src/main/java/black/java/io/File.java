package black.java.io;


import com.silospace.reflection.annotation.BClassName;
import com.silospace.reflection.annotation.BStaticField;

@BClassName("java.io.File")
public interface File {
    @BStaticField
    Object fs();
}
