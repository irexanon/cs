package black.android.security.net.config;

import android.content.Context;
import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.lang.Void;
import java.lang.reflect.Method;

@BClassNameNotProcess("android.security.net.config.NetworkSecurityConfigProvider")
public interface NetworkSecurityConfigProviderStatic {
  @BMethodCheckNotProcess
  Method _check_install(Context Context0);

  Void install(Context Context0);
}
