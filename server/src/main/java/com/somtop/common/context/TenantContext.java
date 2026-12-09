package com.somtop.common.context;

public final class TenantContext {
    private static final ThreadLocal<TenantInfo> HOLDER = new ThreadLocal<>();
    private TenantContext() {}
    public static void set(TenantInfo info) { HOLDER.set(info); }
    public static TenantInfo get() { return HOLDER.get(); }
    public static Long tenantId() { TenantInfo i = get(); return i == null ? null : i.tenantId(); }
    public static Long storeId() { TenantInfo i = get(); return i == null ? null : i.storeId(); }
    public static Long userId() { TenantInfo i = get(); return i == null ? null : i.userId(); }
    public static String audience() { TenantInfo i = get(); return i == null ? null : i.audience(); }
    public static Long actorId() { TenantInfo i = get(); return i == null ? null : i.actorId(); }
    public static void clear() { HOLDER.remove(); }
}
