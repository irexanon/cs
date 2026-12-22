package com.aiyakuaile.clonespace.bean

import android.graphics.drawable.Drawable


/** [independentInstance] is the independent-copy number (>= 1) when
 *  [isIndependentInstall]; 0 for virtual clones. Card identity for an
 *  independent copy is (packageName, independentInstance): one space
 *  may hold several instances of the same original app. */
data class AppInfo(val name:String,val icon:Drawable?,val packageName:String,val sourceDir:String,val isXpModule:Boolean,val isIndependentInstall:Boolean=false,val independentInstance:Int=0)