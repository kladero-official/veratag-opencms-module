package com.kladero.veratag.opencms.host;

import org.opencms.main.OpenCms;

public final class AdminPaths {
    private AdminPaths() {}

    public static String module() {
        return OpenCms.getSystemInfo().getOpenCmsContext()
                + "/system/modules/com.kladero.veratag.opencms";
    }

    public static String assets() {
        return module() + "/resources";
    }

    public static String page(String page) {
        return module() + "/admin/index.jsp?page=" + page;
    }

    public static String api() {
        return module() + "/admin/api.jsp";
    }
}
