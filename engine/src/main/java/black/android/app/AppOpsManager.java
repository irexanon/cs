package black.android.app;

import android.os.IInterface;

import com.silospace.reflection.annotation.BClassName;
import com.silospace.reflection.annotation.BField;

@BClassName("android.app.AppOpsManager")
public interface AppOpsManager {
    @BField
    IInterface mService();
}
