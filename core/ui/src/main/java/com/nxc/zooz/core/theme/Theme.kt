package com.nxc.zooz.core.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val DarkColorScheme = darkColorScheme(
    primary                = ZoozPrimaryDark,
    onPrimary              = ZoozOnPrimaryDark,
    primaryContainer       = ZoozPrimaryContainerDark,
    onPrimaryContainer     = ZoozOnPrimaryContainerDark,

    secondary              = ZoozSecondaryDark,
    onSecondary            = ZoozOnSecondaryDark,
    secondaryContainer     = ZoozSecondaryContainerDark,
    onSecondaryContainer   = ZoozOnSecondaryContainerDark,

    tertiary               = ZoozTertiaryDark,
    onTertiary             = ZoozOnTertiaryDark,
    tertiaryContainer      = ZoozTertiaryContainerDark,
    onTertiaryContainer    = ZoozOnTertiaryContainerDark,

    background             = ZoozBackgroundDark,
    onBackground           = ZoozOnSurfaceDark,

    surface                = ZoozSurfaceDark,
    onSurface              = ZoozOnSurfaceDark,
    surfaceVariant         = ZoozSurfaceVariantDark,
    onSurfaceVariant       = ZoozOnSurfaceVariantDark,

    surfaceContainer       = ZoozSurfaceContainerDark,
    surfaceContainerHigh   = ZoozSurfaceContainerDark,
    surfaceContainerHighest= ZoozSurfaceContainerDark,

    outline                = ZoozOutlineDark,
    outlineVariant         = ZoozOutlineVariantDark,

    error                  = ZoozErrorColor,
    errorContainer         = ZoozErrorContainerDark,
    onErrorContainer       = ZoozOnErrorContainerDark,
)

@Composable
fun ZoozTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        typography  = ZoozTypography,
        content     = content
    )
}
