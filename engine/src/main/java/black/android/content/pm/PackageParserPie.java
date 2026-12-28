package black.android.content.pm;


import android.content.pm.PackageParser;

import com.silospace.reflection.annotation.BClassName;
import com.silospace.reflection.annotation.BStaticMethod;

@BClassName("android.content.pm.PackageParser")
public interface PackageParserPie {
    @BStaticMethod
    void collectCertificates(PackageParser.Package p, boolean skipVerify);
}
