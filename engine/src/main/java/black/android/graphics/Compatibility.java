package black.android.graphics;

import com.silospace.reflection.annotation.BClassName;
import com.silospace.reflection.annotation.BStaticMethod;


@BClassName("android.graphics.Compatibility")
public interface Compatibility {
    @BStaticMethod
    void setTargetSdkVersion(int targetSdkVersion);
}
