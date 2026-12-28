package black.android.content.pm;


import com.silospace.reflection.annotation.BClassName;
import com.silospace.reflection.annotation.BField;
import com.silospace.reflection.annotation.BMethod;

@BClassName("android.content.pm.ApplicationInfo")
public interface ApplicationInfoP {
    @BField
    String[] splitClassLoaderNames();

    @BMethod
    void setHiddenApiEnforcementPolicy(int int0);
}
