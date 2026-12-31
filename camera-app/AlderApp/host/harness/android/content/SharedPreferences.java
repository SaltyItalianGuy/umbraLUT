// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package android.content;
public interface SharedPreferences {
 String getString(String key,String none);
 boolean getBoolean(String key,boolean none);
 Editor edit();
 interface Editor{
    Editor putString(String key,String v);
    Editor putBoolean(String key,boolean v);
    Editor remove(String key);
    boolean commit();
    void apply();
 }
}
