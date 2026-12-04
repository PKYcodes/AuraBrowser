package com.aura.browser.feature.browser.engine

import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.lang.reflect.ParameterizedType
import java.lang.reflect.Proxy

/**
 * Answers GeckoView's WebExtension install/update permission prompts with a confirmation dialog.
 *
 * Handles both primitive `boolean` and boxed `java.lang.Boolean` constructors in GeckoView's
 * `WebExtension.PermissionPromptResponse(Boolean isPermissionsGranted, Boolean isPrivateModeGranted,
 * Boolean isTechnicalAndInteractionDataGranted)`.
 */
internal object AuraExtensionPromptDelegate {

    fun create(queue: BrowserPromptQueue, onEvent: (String) -> Unit): WebExtensionController.PromptDelegate {
        val handler = InvocationHandler { proxy, method, args ->
            when {
                method.declaringClass == Any::class.java -> when (method.name) {
                    "hashCode" -> System.identityHashCode(proxy)
                    "equals" -> proxy === args?.firstOrNull()
                    else -> "AuraExtensionPromptDelegate"
                }
                isPromptCallback(method) -> handlePrompt(queue, onEvent, method, args ?: emptyArray())
                else -> defaultValue(method.returnType)
            }
        }
        return Proxy.newProxyInstance(
            WebExtensionController.PromptDelegate::class.java.classLoader,
            arrayOf(WebExtensionController.PromptDelegate::class.java),
            handler,
        ) as WebExtensionController.PromptDelegate
    }

    private fun isPromptCallback(method: Method): Boolean =
        GeckoResult::class.java.isAssignableFrom(method.returnType) &&
            (method.name.startsWith("onInstall") ||
                method.name.startsWith("onUpdate") ||
                method.name.startsWith("onOptional"))

    private fun handlePrompt(queue: BrowserPromptQueue, onEvent: (String) -> Unit, method: Method, args: Array<Any?>): Any {
        val extension = args.filterIsInstance<WebExtension>().firstOrNull()
        val extensionName = extension?.metaData?.name ?: "this extension"
        val stringLists = args.filterIsInstance<Array<*>>().map { array -> array.filterIsInstance<String>() }
        val permissions = stringLists.flatten().distinct()

        val action = when {
            method.name.startsWith("onUpdate") -> "Update"
            method.name.startsWith("onOptional") -> "Allow more access for"
            else -> "Add"
        }

        onEvent("Permission request received for $extensionName.")
        val result = GeckoResult<Any>()
        queue.enqueue(
            BrowserPrompt.Confirm(
                id = queue.nextId(),
                title = "$action $extensionName?",
                message = describePermissions(permissions),
                onResult = { allow ->
                    val response = buildResponse(method, allow, onEvent)
                    if (response != null) {
                        onEvent(
                            if (allow) "Approved $extensionName – installing…"
                            else "Cancelled installation of $extensionName."
                        )
                        result.complete(response)
                    } else {
                        onEvent("ERROR: couldn’t build response for ${method.genericReturnType}.")
                        result.completeExceptionally(IllegalStateException("Unsupported prompt response type"))
                    }
                },
            )
        )
        return result
    }

    private fun describePermissions(permissions: List<String>): String {
        if (permissions.isEmpty()) return "This extension doesn’t ask for any special permissions."
        val readable = permissions.map { permission ->
            when (permission) {
                "<all_urls>", "*://*/*", "http://*/*", "https://*/*" -> "Access your data on all websites"
                "tabs" -> "Read the list of open tabs"
                "webRequest", "webRequestBlocking" -> "Monitor and block network requests"
                "storage", "unlimitedStorage" -> "Store its own data"
                "cookies" -> "Read and change cookies"
                "history" -> "Read your browsing history"
                "downloads" -> "Manage downloads"
                "clipboardWrite" -> "Copy to the clipboard"
                "notifications" -> "Show notifications"
                "nativeMessaging" -> "Exchange messages with the app"
                else -> permission
            }
        }.distinct()
        return "It will be able to:
• " + readable.joinToString("
• ")
    }

    private fun buildResponse(method: Method, allow: Boolean, onEvent: (String) -> Unit): Any? {
        val responseType = (method.genericReturnType as? ParameterizedType)
            ?.actualTypeArguments
            ?.firstOrNull() as? Class<*>
        if (responseType == null) {
            onEvent("ERROR: unknown response type for ${method.toGenericString()}")
            return null
        }

        return when {
            responseType == AllowOrDeny::class.java -> if (allow) AllowOrDeny.ALLOW else AllowOrDeny.DENY
            responseType == java.lang.Boolean::class.java -> allow
            responseType.isEnum -> responseType.enumConstants?.firstOrNull { constant ->
                (constant as Enum<*>).name.equals(if (allow) "ALLOW" else "DENY", ignoreCase = true)
            }
            else -> instantiate(responseType, allow, onEvent)
        }
    }

    private fun isBooleanParam(type: Class<*>): Boolean =
        type == java.lang.Boolean.TYPE || type == java.lang.Boolean::class.java

    /**
     * Instantiates `WebExtension.PermissionPromptResponse(Boolean isPermissionsGranted,
     * Boolean isPrivateModeGranted, Boolean isTechnicalAndInteractionDataGranted)`.
     */
    private fun instantiate(type: Class<*>, allow: Boolean, onEvent: (String) -> Unit): Any? {
        val constructors = type.constructors.sortedByDescending { it.parameterTypes.size }
        for (constructor in constructors) {
            val values = constructor.parameterTypes.mapIndexed { index, parameter ->
                when {
                    isBooleanParam(parameter) -> when (index) {
                        0 -> java.lang.Boolean.valueOf(allow) // isPermissionsGranted
                        1 -> java.lang.Boolean.valueOf(allow) // isPrivateModeGranted
                        else -> java.lang.Boolean.FALSE       // isTechnicalAndInteractionDataGranted
                    }
                    else -> defaultValue(parameter)
                }
            }
            try {
                return constructor.newInstance(*values.toTypedArray())
            } catch (t: Throwable) {
                onEvent("constructor ${constructor} failed: ${t.cause?.message ?: t.message}")
            }
        }

        for (factory in type.methods) {
            if (!Modifier.isStatic(factory.modifiers) || !type.isAssignableFrom(factory.returnType)) continue
            val params = factory.parameterTypes
            if (params.isNotEmpty() && params.all(::isBooleanParam)) {
                try {
                    return factory.invoke(
                        null,
                        *Array<Any>(params.size) { index ->
                            java.lang.Boolean.valueOf(index <= 1 && allow)
                        },
                    )
                } catch (t: Throwable) {
                    onEvent("factory ${factory.name} failed: ${t.cause?.message ?: t.message}")
                }
            }
        }

        onEvent("No way to create ${type.name}.")
        return null
    }

    private fun defaultValue(type: Class<*>): Any? = when (type) {
        java.lang.Boolean.TYPE, java.lang.Boolean::class.java -> java.lang.Boolean.FALSE
        java.lang.Integer.TYPE, java.lang.Integer::class.java -> 0
        java.lang.Long.TYPE, java.lang.Long::class.java -> 0L
        else -> null
    }
}
