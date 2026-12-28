package black.android.os;


import com.silospace.reflection.annotation.BClassName;
import com.silospace.reflection.annotation.BStaticMethod;

@BClassName("android.os.Process")
public interface Process {
    @BStaticMethod
    void setArgV0(String String0);
}
