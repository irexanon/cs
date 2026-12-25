package com.silospace.app.util

import com.silospace.app.data.AppsRepository

import com.silospace.app.view.apps.AppsFactory
import com.silospace.app.view.list.ListFactory



object InjectionUtil {

    private val appsRepository = AppsRepository()



    fun getAppsFactory() : AppsFactory {
        return AppsFactory(appsRepository)
    }

    fun getListFactory(): ListFactory {
        return ListFactory(appsRepository)
    }

}