package black.android.app;

import android.os.IBinder;

import com.silospace.reflection.annotation.BClassName;
import com.silospace.reflection.annotation.BMethod;

@BClassName("android.app.ClientTransactionHandler")
public interface ClientTransactionHandler {
    @BMethod
    Object getActivityClient(IBinder IBinder0);
}
