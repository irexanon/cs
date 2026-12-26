package black.android.content.pm;

import android.content.pm.PackageParser;
import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.lang.Void;
import java.lang.reflect.Method;

@BClassNameNotProcess("android.content.pm.PackageParser")
public interface PackageParserPieStatic {
  @BMethodCheckNotProcess
  Method _check_collectCertificates(PackageParser.Package p, boolean skipVerify);

  Void collectCertificates(PackageParser.Package p, boolean skipVerify);
}
