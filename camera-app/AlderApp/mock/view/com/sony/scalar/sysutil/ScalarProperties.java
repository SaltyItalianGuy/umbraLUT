// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package com.sony.scalar.sysutil;
public class ScalarProperties {
 public static final String PROP_MODEL_NAME="model.name";
 public static String getString(String k){return k.equals(PROP_MODEL_NAME)?"ILCE-7":null;}
}
