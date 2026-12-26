package black.android.net;

import android.os.IBinder;
import android.os.IInterface;
import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.lang.reflect.Method;

@BClassNameNotProcess("android.net.IConnectivityManager$Stub")
public interface IConnectivityManagerStubStatic {
  @BMethodCheckNotProcess
  Method _check_asInterface(IBinder IBinder0);

  IInterface asInterface(IBinder IBinder0);
}
