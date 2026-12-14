package io.github.somilkhan.instaeclipse2.mods.devops.config;

import androidx.core.content.FileProvider;

/** Separate authority so an override grant cannot expose installer files. */
public final class OverrideProvider extends FileProvider { }
