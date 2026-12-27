# WorkManager 2.7 (pulled in by Glance) creates input mergers by reflection, and R8 full mode drops their constructors
# unless kept: then no work can start, including the session that renders the home screen widget.
-keepclassmembers class * extends androidx.work.InputMerger {
    public <init>();
}

# Glance creates widget action callbacks (actionRunCallback<…>) by reflection from their class name.
-keepclassmembers class * implements androidx.glance.appwidget.action.ActionCallback {
    public <init>();
}
