package com.nxc.zooz.editor.data.textmate

import android.content.Context
import io.github.rosemoe.sora.lang.EmptyLanguage
import io.github.rosemoe.sora.lang.Language
import io.github.rosemoe.sora.langs.textmate.TextMateColorScheme
import io.github.rosemoe.sora.langs.textmate.TextMateLanguage
import io.github.rosemoe.sora.langs.textmate.registry.FileProviderRegistry
import io.github.rosemoe.sora.langs.textmate.registry.GrammarRegistry
import io.github.rosemoe.sora.langs.textmate.registry.ThemeRegistry
import io.github.rosemoe.sora.langs.textmate.registry.model.ThemeModel
import io.github.rosemoe.sora.langs.textmate.registry.provider.AssetsFileResolver
import io.github.rosemoe.sora.widget.CodeEditor
import org.eclipse.tm4e.core.registry.IThemeSource

object SoraTextMateManager {

    private var isInitialized = false

    fun init(context: Context) {
        if (isInitialized) return
        runCatching {
            FileProviderRegistry.getInstance().addFileProvider(
                AssetsFileResolver(context.assets)
            )

            runCatching {
                val stream = FileProviderRegistry.getInstance().tryGetInputStream("textmate/dark_plus.json")
                if (stream != null) {
                    val themeSource = IThemeSource.fromInputStream(stream, "textmate/dark_plus.json", null)
                    ThemeRegistry.getInstance().loadTheme(ThemeModel(themeSource, "dark_plus"))
                    ThemeRegistry.getInstance().setTheme("dark_plus")
                }
            }

            runCatching {
                GrammarRegistry.getInstance().loadGrammars("textmate/languages.json")
            }

            isInitialized = true
        }
    }

    fun getLanguageForFile(filePath: String): Language {
        val extension = filePath.substringAfterLast('.', "").lowercase()
        val scope = when (extension) {
            "kt", "kts" -> "source.kotlin"
            "py" -> "source.python"
            "sh", "bash", "zsh" -> "source.shell"
            "js" -> "source.js"
            "ts" -> "source.ts"
            "json" -> "source.json"
            "rs" -> "source.rust"
            "html" -> "text.html.basic"
            "md" -> "text.html.markdown"
            "xml" -> "text.xml"
            "c" -> "source.c"
            "cpp", "cc", "cxx", "h", "hpp" -> "source.cpp"
            "java" -> "source.java"
            else -> null
        }

        if (scope != null) {
            val lang = runCatching {
                TextMateLanguage.create(scope, true)
            }.getOrNull()
            if (lang != null) return lang
        }

        return EmptyLanguage()
    }

    fun applyThemeIfAvailable(editor: CodeEditor) {
        val hasTheme = ThemeRegistry.getInstance().currentThemeModel != null
        if (!hasTheme) return
        runCatching {
            val scheme = TextMateColorScheme.create(ThemeRegistry.getInstance())
            editor.colorScheme = scheme
        }
    }
}
