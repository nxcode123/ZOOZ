package com.nxc.zooz.gui.ui.components

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun NoVncContent(
    url: String = "http://127.0.0.1:6080/vnc.html?autoconnect=true&resize=scale&view_only=false",
    isServerRunning: Boolean = true,
    isTrackpadMode: Boolean = true,
    onWebViewReady: (WebView) -> Unit = {},
    modifier: Modifier = Modifier
) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                isFocusable = true
                isFocusableInTouchMode = true
                isClickable = true
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.databaseEnabled = true
                settings.allowFileAccess = true
                settings.allowContentAccess = true
                @Suppress("DEPRECATION")
                settings.allowFileAccessFromFileURLs = true
                @Suppress("DEPRECATION")
                settings.allowUniversalAccessFromFileURLs = true
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                settings.cacheMode = WebSettings.LOAD_NO_CACHE

                setOnTouchListener { v, _ ->
                    v.parent?.requestDisallowInterceptTouchEvent(true)
                    false
                }

                webViewClient = object : WebViewClient() {
                    private var hasError = false

                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                        super.onPageStarted(view, url, favicon)
                        hasError = false
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        injectTouchScript(view, isTrackpadMode)
                    }

                    override fun onReceivedError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        error: WebResourceError?
                    ) {
                        super.onReceivedError(view, request, error)
                        if (request?.isForMainFrame == true) {
                            hasError = true
                            view?.postDelayed({
                                view.reload()
                            }, 1500)
                        }
                    }
                }

                if (isServerRunning) {
                    loadUrl(url)
                }
                onWebViewReady(this)
            }
        },
        update = { webView ->
            if (isServerRunning && webView.url != url) {
                webView.loadUrl(url)
            }
            webView.evaluateJavascript("window.isZOOZTrackpad = $isTrackpadMode;", null)
        },
        onRelease = { webView ->
            webView.stopLoading()
            webView.destroy()
        }
    )
}

private fun injectTouchScript(webView: WebView?, isTrackpadMode: Boolean) {
    if (webView == null) return
    val script = """
        (function() {
            if (window.__zoozTouchpadInstalled) {
                window.isZOOZTrackpad = $isTrackpadMode;
                return;
            }
            window.__zoozTouchpadInstalled = true;
            window.isZOOZTrackpad = $isTrackpadMode;

            let style = document.createElement('style');
            style.innerHTML = '#noVNC_fullscreen_button { display: none !important; }';
            document.head.appendChild(style);

            function getCanvas() {
                return document.querySelector('#noVNC_container canvas') || document.querySelector('canvas');
            }

            function getContainer() {
                let canvas = getCanvas();
                return document.querySelector('#noVNC_container') || (canvas ? canvas.parentElement : null);
            }

            let normX = 0.5;
            let normY = 0.5;
            let touchStartX = 0, touchStartY = 0;
            let lastTouchX = 0, lastTouchY = 0;
            let gestureStartTime = 0;
            let totalMovedPx = 0;
            let maxFingers = 0;
            let isDraggingLeft = false;
            let lastTapTime = 0;
            let lastPinchDist = 0;
            let lastCenterX = 0, lastCenterY = 0;
            let activeTouchCount = 0;
            let longPressTimer = null;
            let longPressTriggered = false;
            let zoom = 1.0;
            let panX = 0;
            let panY = 0;

            function clamp(val, min, max) {
                return Math.max(min, Math.min(max, val));
            }

            function updateTransform() {
                let container = getContainer();
                if (container) {
                    container.style.transformOrigin = '0 0';
                    container.style.transform = 'translate(' + panX + 'px, ' + panY + 'px) scale(' + zoom + ')';
                }
            }

            function isControlBar(target) {
                if (!target) return false;
                return target.closest('#noVNC_control_bar') !== null || target.closest('#noVNC_control_bar_anchor') !== null;
            }

            function dispatchSyntheticMouseEvent(canvas, type, clientX, clientY, button, buttons) {
                const target = (type === 'mousedown')
                    ? (document.querySelector('#noVNC_container canvas') || canvas)
                    : (document.getElementById('noVNC_mouse_capture_elem') || document.querySelector('#noVNC_container canvas') || canvas);
                const mouseEvent = new MouseEvent(type, {
                    view: window,
                    detail: type === 'mousemove' ? 0 : 1,
                    clientX: clientX,
                    clientY: clientY,
                    button: button,
                    buttons: buttons,
                    bubbles: true,
                    cancelable: true
                });
                target.dispatchEvent(mouseEvent);
            }

            window.addEventListener('touchstart', function(e) {
                if (!window.isZOOZTrackpad) return;
                if (isControlBar(e.target)) return;

                let canvas = getCanvas();
                if (!canvas) return;

                e.preventDefault();
                e.stopImmediatePropagation();

                activeTouchCount = e.touches.length;
                maxFingers = Math.max(maxFingers, activeTouchCount);
                let now = Date.now();

                if (longPressTimer) {
                    clearTimeout(longPressTimer);
                    longPressTimer = null;
                }

                if (activeTouchCount === 1) {
                    let t = e.touches[0];
                    touchStartX = t.clientX;
                    touchStartY = t.clientY;
                    lastTouchX = t.clientX;
                    lastTouchY = t.clientY;
                    gestureStartTime = now;
                    totalMovedPx = 0;
                    longPressTriggered = false;

                    let isSecondTap = (now - lastTapTime) < 420;

                    if (isSecondTap) {
                        lastTapTime = 0;
                        isDraggingLeft = true;
                        let rect = canvas.getBoundingClientRect();
                        let clientX = rect.left + normX * rect.width;
                        let clientY = rect.top + normY * rect.height;
                        dispatchSyntheticMouseEvent(canvas, 'mousedown', clientX, clientY, 0, 1);
                    } else {
                        isDraggingLeft = false;
                        longPressTimer = setTimeout(function() {
                            if (maxFingers === 1 && totalMovedPx <= 8 && !longPressTriggered && !isDraggingLeft) {
                                longPressTriggered = true;
                                let rect = canvas.getBoundingClientRect();
                                let clientX = rect.left + normX * rect.width;
                                let clientY = rect.top + normY * rect.height;
                                dispatchSyntheticMouseEvent(canvas, 'mousedown', clientX, clientY, 2, 2);
                                dispatchSyntheticMouseEvent(canvas, 'mouseup', clientX, clientY, 2, 0);
                                let ctxEv = new MouseEvent('contextmenu', {
                                    clientX: clientX,
                                    clientY: clientY,
                                    button: 2,
                                    buttons: 2,
                                    bubbles: true,
                                    cancelable: true
                                });
                                canvas.dispatchEvent(ctxEv);
                                try { navigator.vibrate?.(40); } catch(err) {}
                            }
                        }, 420);
                    }
                } else if (activeTouchCount === 2) {
                    maxFingers = 2;
                    let t1 = e.touches[0];
                    let t2 = e.touches[1];
                    lastPinchDist = Math.hypot(t2.clientX - t1.clientX, t2.clientY - t1.clientY);
                    lastCenterX = (t1.clientX + t2.clientX) / 2;
                    lastCenterY = (t1.clientY + t2.clientY) / 2;
                } else if (activeTouchCount >= 3) {
                    maxFingers = 3;
                }
            }, { passive: false, capture: true });

            window.addEventListener('touchmove', function(e) {
                if (!window.isZOOZTrackpad) return;
                if (isControlBar(e.target)) return;

                let canvas = getCanvas();
                if (!canvas) return;

                e.preventDefault();
                e.stopImmediatePropagation();

                maxFingers = Math.max(maxFingers, e.touches.length);
                let rect = canvas.getBoundingClientRect();

                if (e.touches.length === 1 && maxFingers === 1) {
                    let t = e.touches[0];
                    let dx = t.clientX - lastTouchX;
                    let dy = t.clientY - lastTouchY;
                    lastTouchX = t.clientX;
                    lastTouchY = t.clientY;

                    let moveDist = Math.hypot(dx, dy);
                    totalMovedPx += moveDist;

                    if (totalMovedPx > 8 && longPressTimer) {
                        clearTimeout(longPressTimer);
                        longPressTimer = null;
                    }

                    let speed = moveDist;
                    let accel = 1.2 + Math.min(1.0, speed / 15) * 1.0;

                    if (rect.width > 0 && rect.height > 0) {
                        normX = clamp(normX + (dx / (rect.width * zoom)) * accel * 1.2, 0, 1);
                        normY = clamp(normY + (dy / (rect.height * zoom)) * accel * 1.2, 0, 1);
                    }

                    let clientX = rect.left + normX * rect.width;
                    let clientY = rect.top + normY * rect.height;
                    window._zoozNormX = normX;
                    window._zoozNormY = normY;
                    window._zoozCursorX = normX * (canvas.width || 1280);
                    window._zoozCursorY = normY * (canvas.height || 720);

                    let now = Date.now();
                    let isSecondTapMove = (now - lastTapTime < 420) || isDraggingLeft;

                    if (isSecondTapMove && totalMovedPx > 4 && !isDraggingLeft && !longPressTriggered) {
                        if (longPressTimer) {
                            clearTimeout(longPressTimer);
                            longPressTimer = null;
                        }
                        isDraggingLeft = true;
                        dispatchSyntheticMouseEvent(canvas, 'mousedown', clientX, clientY, 0, 1);
                    }

                    if (isDraggingLeft) {
                        dispatchSyntheticMouseEvent(canvas, 'mousemove', clientX, clientY, 0, 1);
                    } else if (!longPressTriggered) {
                        dispatchSyntheticMouseEvent(canvas, 'mousemove', clientX, clientY, 0, 0);
                    }

                } else if (e.touches.length === 2) {
                    let t1 = e.touches[0];
                    let t2 = e.touches[1];
                    let cx = (t1.clientX + t2.clientX) / 2;
                    let cy = (t1.clientY + t2.clientY) / 2;
                    let dx = cx - lastCenterX;
                    let dy = cy - lastCenterY;
                    lastCenterX = cx;
                    lastCenterY = cy;

                    let moveDist = Math.hypot(dx, dy);
                    totalMovedPx += moveDist;

                    let pinchDist = Math.hypot(t2.clientX - t1.clientX, t2.clientY - t1.clientY);
                    let pinchDelta = pinchDist - lastPinchDist;
                    lastPinchDist = pinchDist;

                    let clientX = rect.left + normX * rect.width;
                    let clientY = rect.top + normY * rect.height;

                    if (Math.abs(pinchDelta) > 2) {
                        let oldZoom = zoom;
                        zoom = clamp(zoom + pinchDelta * 0.008, 1.0, 3.5);
                        if (zoom <= 1.02) {
                            zoom = 1.0;
                            panX = 0;
                            panY = 0;
                        } else {
                            panX = clientX - (clientX - panX) * (zoom / oldZoom);
                            panY = clientY - (clientY - panY) * (zoom / oldZoom);
                        }
                        updateTransform();
                    } else {
                        if (zoom > 1.05) {
                            panX += dx;
                            panY += dy;
                            updateTransform();
                        } else {
                            let wheelEv = new WheelEvent('wheel', {
                                deltaX: -dx * 1.6,
                                deltaY: -dy * 1.6,
                                clientX: clientX,
                                clientY: clientY,
                                bubbles: true,
                                cancelable: true
                            });
                            canvas.dispatchEvent(wheelEv);
                        }
                    }
                }
            }, { passive: false, capture: true });

            window.addEventListener('touchend', function(e) {
                if (!window.isZOOZTrackpad) return;
                if (isControlBar(e.target)) return;

                let canvas = getCanvas();
                if (!canvas) return;

                e.preventDefault();
                e.stopImmediatePropagation();

                if (longPressTimer) {
                    clearTimeout(longPressTimer);
                    longPressTimer = null;
                }

                let now = Date.now();
                let touchDuration = now - gestureStartTime;
                let rect = canvas.getBoundingClientRect();
                let clientX = rect.left + normX * rect.width;
                let clientY = rect.top + normY * rect.height;

                if (e.touches.length === 0) {
                    if (maxFingers === 1) {
                        if (isDraggingLeft) {
                            dispatchSyntheticMouseEvent(canvas, 'mouseup', clientX, clientY, 0, 0);
                            isDraggingLeft = false;
                        } else if (longPressTriggered) {
                            // Handled
                        } else if (totalMovedPx < 10 && touchDuration < 300) {
                            dispatchSyntheticMouseEvent(canvas, 'mousedown', clientX, clientY, 0, 1);
                            dispatchSyntheticMouseEvent(canvas, 'mouseup', clientX, clientY, 0, 0);
                            lastTapTime = now;
                        }
                    } else if (maxFingers === 2) {
                        if (totalMovedPx < 16 && touchDuration < 300) {
                            dispatchSyntheticMouseEvent(canvas, 'mousedown', clientX, clientY, 2, 2);
                            dispatchSyntheticMouseEvent(canvas, 'mouseup', clientX, clientY, 2, 0);
                            let ctxEv = new MouseEvent('contextmenu', {
                                clientX: clientX,
                                clientY: clientY,
                                button: 2,
                                buttons: 2,
                                bubbles: true,
                                cancelable: true
                            });
                            canvas.dispatchEvent(ctxEv);
                        }
                    } else if (maxFingers === 3) {
                        if (totalMovedPx < 18 && touchDuration < 320) {
                            dispatchSyntheticMouseEvent(canvas, 'mousedown', clientX, clientY, 1, 4);
                            dispatchSyntheticMouseEvent(canvas, 'mouseup', clientX, clientY, 1, 0);
                        }
                    }
                    maxFingers = 0;
                    isDraggingLeft = false;
                    longPressTriggered = false;
                }
                activeTouchCount = e.touches.length;
            }, { passive: false, capture: true });

            window.addEventListener('touchcancel', function(e) {
                if (!window.isZOOZTrackpad) return;
                if (isControlBar(e.target)) return;
                e.preventDefault();
                e.stopImmediatePropagation();
                if (longPressTimer) {
                    clearTimeout(longPressTimer);
                    longPressTimer = null;
                }
                if (isDraggingLeft) {
                    let canvas = getCanvas();
                    if (canvas) {
                        let rect = canvas.getBoundingClientRect();
                        let clientX = rect.left + normX * rect.width;
                        let clientY = rect.top + normY * rect.height;
                        dispatchSyntheticMouseEvent(canvas, 'mouseup', clientX, clientY, 0, 0);
                    }
                }
                maxFingers = 0;
                isDraggingLeft = false;
                longPressTriggered = false;
                activeTouchCount = 0;
            }, { passive: false, capture: true });
        })();
    """.trimIndent()
    webView.evaluateJavascript(script, null)
}


