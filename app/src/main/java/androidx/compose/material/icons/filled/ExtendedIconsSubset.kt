package androidx.compose.material.icons.filled

import androidx.compose.material.icons.Icons
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

private fun buildMaterialIcon(name: String, pathData: String): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        addPath(
            pathData = PathParser().parsePathString(pathData).toNodes(),
            fill = SolidColor(Color.Black)
        )
    }.build()

private val _accountBalance by lazy { buildMaterialIcon("AccountBalance", "M4,10v7h3v-7H4zM10,10v7h3v-7H10zM2,22h19v-3H2v3zM16,10v7h3v-7H16zM11.5,1L2,6v2h19V6L11.5,1z") }
val Icons.Filled.AccountBalance: ImageVector get() = _accountBalance

private val _accountBalanceWallet by lazy { buildMaterialIcon("AccountBalanceWallet", "M21,18v1c0,1.1 -0.9,2 -2,2H5c-1.11,0 -2,-0.9 -2,-2V5c0,-1.1 0.89,-2 2,-2h14c1.1,0 2,0.9 2,2v1h-9c-1.11,0 -2,0.9 -2,2v8c0,1.1 0.89,2 2,2h9zM12,16h10V8H12v8zM16,13.5c-0.83,0 -1.5,-0.67 -1.5,-1.5s0.67,-1.5 1.5,-1.5 1.5,0.67 1.5,1.5 -0.67,1.5 -1.5,1.5z") }
val Icons.Filled.AccountBalanceWallet: ImageVector get() = _accountBalanceWallet

private val _addCircleOutline by lazy { buildMaterialIcon("AddCircleOutline", "M13,7h-2v4H7v2h4v4h2v-4h4v-2h-4V7zM12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2zM12,20c-4.41,0 -8,-3.59 -8,-8s3.59,-8 8,-8 8,3.59 8,8 -3.59,8 -8,8z") }
val Icons.Filled.AddCircleOutline: ImageVector get() = _addCircleOutline

private val _assessment by lazy { buildMaterialIcon("Assessment", "M19,3H5c-1.1,0 -2,0.9 -2,2v14c0,1.1 0.9,2 2,2h14c1.1,0 2,-0.9 2,-2V5c0,-1.1 -0.9,-2 -2,-2zM9,17H7v-7h2v7zM13,17h-2V7h2v10zM17,17h-2v-4h2v4z") }
val Icons.Filled.Assessment: ImageVector get() = _assessment

private val _autorenew by lazy { buildMaterialIcon("Autorenew", "M12,6v3l4,-4 -4,-4v3c-4.42,0 -8,3.58 -8,8 0,1.57 0.46,3.03 1.24,4.26L6.7,14.8c-0.45,-0.83 -0.7,-1.79 -0.7,-2.8 0,-3.31 2.69,-6 6,-6zM18.76,7.74L17.3,9.2c0.44,0.84 0.7,1.79 0.7,2.8 0,3.31 -2.69,6 -6,6v-3l-4,4 4,4v-3c4.42,0 8,-3.58 8,-8 0,-1.57 -0.46,-3.03 -1.24,-4.26z") }
val Icons.Filled.Autorenew: ImageVector get() = _autorenew

private val _barChart by lazy { buildMaterialIcon("BarChart", "M4,9h4v11H4zM16,13h4v7h-4zM10,4h4v16h-4z") }
val Icons.Filled.BarChart: ImageVector get() = _barChart

private val _block by lazy { buildMaterialIcon("Block", "M12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2zM4,12c0,-4.42 3.58,-8 8,-8 1.85,0 3.55,0.63 4.9,1.69L5.69,16.9C4.63,15.55 4,13.85 4,12zM12,20c-1.85,0 -3.55,-0.63 -4.9,-1.69L18.31,7.1C19.37,8.45 20,10.15 20,12c0,4.42 -3.58,8 -8,8z") }
val Icons.Filled.Block: ImageVector get() = _block

private val _calculate by lazy { buildMaterialIcon("Calculate", "M19,3H5c-1.1,0 -2,0.9 -2,2v14c0,1.1 0.9,2 2,2h14c1.1,0 2,-0.9 2,-2V5c0,-1.1 -0.9,-2 -2,-2zM13.03,7.06L14.09,6l1.41,1.41L16.91,6l1.06,1.06 -1.41,1.41 1.41,1.41 -1.06,1.06 -1.41,-1.4 -1.41,1.41 -1.06,-1.06 1.41,-1.41 -1.41,-1.42zM6.25,7.72h5v1.5h-5v-1.5zM11.5,16h-2v2H8v-2H6v-1.5h2v-2h1.5v2h2V16zM18,17.25h-5v-1.5h5v1.5zM18,14.75h-5v-1.5h5v1.5z") }
val Icons.Filled.Calculate: ImageVector get() = _calculate

private val _code by lazy { buildMaterialIcon("Code", "M9.4,16.6L4.8,12l4.6,-4.6L8,6l-6,6 6,6 1.4,-1.4zM14.6,16.6l4.6,-4.6 -4.6,-4.6L16,6l6,6 -6,6 -1.4,-1.4z") }
val Icons.Filled.Code: ImageVector get() = _code

private val _contentCopy by lazy { buildMaterialIcon("ContentCopy", "M16,1H4c-1.1,0 -2,0.9 -2,2v14h2V3h12V1zM19,5H8c-1.1,0 -2,0.9 -2,2v14c0,1.1 0.9,2 2,2h11c1.1,0 2,-0.9 2,-2V7c0,-1.1 -0.9,-2 -2,-2zM19,21H8V7h11v14z") }
val Icons.Filled.ContentCopy: ImageVector get() = _contentCopy

private val _darkMode by lazy { buildMaterialIcon("DarkMode", "M12,3c-4.97,0 -9,4.03 -9,9s4.03,9 9,9 9,-4.03 9,-9c0,-0.46 -0.04,-0.92 -0.1,-1.36 -0.98,1.37 -2.58,2.26 -4.4,2.26 -2.98,0 -5.4,-2.42 -5.4,-5.4 0,-1.81 0.89,-3.42 2.26,-4.4 -0.44,-0.06 -0.9,-0.1 -1.36,-0.1z") }
val Icons.Filled.DarkMode: ImageVector get() = _darkMode

private val _deleteOutline by lazy { buildMaterialIcon("DeleteOutline", "M6,19c0,1.1 0.9,2 2,2h8c1.1,0 2,-0.9 2,-2V7H6v12zM8,9h8v10H8V9zM15.5,4l-1,-1h-5l-1,1H5v2h14V4h-3.5z") }
val Icons.Filled.DeleteOutline: ImageVector get() = _deleteOutline

private val _description by lazy { buildMaterialIcon("Description", "M14,2H6c-1.1,0 -1.99,0.9 -1.99,2L4,20c0,1.1 0.89,2 1.99,2H18c1.1,0 2,-0.9 2,-2V8l-6,-6zM16,18H8v-2h8v2zM16,14H8v-2h8v2zM13,9V3.5L18.5,9H13z") }
val Icons.Filled.Description: ImageVector get() = _description

private val _download by lazy { buildMaterialIcon("Download", "M5,20h14v-2H5v2zM19,9h-4V3H9v6H5l7,7 7,-7z") }
val Icons.Filled.Download: ImageVector get() = _download

private val _flightTakeoff by lazy { buildMaterialIcon("FlightTakeoff", "M2.5,19h19v2h-19v-2zM22.07,9.64c-0.21,-0.8 -1.04,-1.28 -1.84,-1.06L14.92,10l-6.9,-6.43 -1.93,0.51 4.14,7.17 -4.97,1.33 -1.97,-1.54 -1.45,0.39 2.59,4.49s7.12,-1.9 16.57,-4.43c0.81,-0.23 1.28,-1.05 1.07,-1.85z") }
val Icons.Filled.FlightTakeoff: ImageVector get() = _flightTakeoff

private val _gavel by lazy { buildMaterialIcon("Gavel", "M1,21h12v2H1v-2zM5.24,8.07l2.83,-2.83 14.14,14.14 -2.83,2.83L5.24,8.07zM12.32,1l5.66,5.66 -2.83,2.83 -5.66,-5.66L12.32,1zM3.83,9.48l5.66,5.66 -2.83,2.83L1,12.31l2.83,-2.83z") }
val Icons.Filled.Gavel: ImageVector get() = _gavel

private val _image by lazy { buildMaterialIcon("Image", "M21,19V5c0,-1.1 -0.9,-2 -2,-2H5c-1.1,0 -2,0.9 -2,2v14c0,1.1 0.9,2 2,2h14c1.1,0 2,-0.9 2,-2zM8.5,13.5l2.5,3.01L14.5,12l4.5,6H5l3.5,-4.5z") }
val Icons.Filled.Image: ImageVector get() = _image

private val _inventory2 by lazy { buildMaterialIcon("Inventory2", "M20,2H4C3,2 2,2.9 2,4v3.01C2,7.73 2.43,8.35 3,8.7V20c0,1.1 1.1,2 2,2h14c0.9,0 2,-0.9 2,-2V8.7c0.57,-0.35 1,-0.97 1,-1.69V4C22,2.9 21,2 20,2zM15,14H9v-2h6V14zM20,7H4V4h16V7z") }
val Icons.Filled.Inventory2: ImageVector get() = _inventory2

private val _lightMode by lazy { buildMaterialIcon("LightMode", "M12,7c-2.76,0 -5,2.24 -5,5s2.24,5 5,5 5,-2.24 5,-5 -2.24,-5 -5,-5zM2,13h2c0.55,0 1,-0.45 1,-1s-0.45,-1 -1,-1H2c-0.55,0 -1,0.45 -1,1s0.45,1 1,1zM20,13h2c0.55,0 1,-0.45 1,-1s-0.45,-1 -1,-1h-2c-0.55,0 -1,0.45 -1,1s0.45,1 1,1zM11,2v2c0,0.55 0.45,1 1,1s1,-0.45 1,-1V2c0,-0.55 -0.45,-1 -1,-1s-1,0.45 -1,1zM11,20v2c0,0.55 0.45,1 1,1s1,-0.45 1,-1v-2c0,-0.55 -0.45,-1 -1,-1s-1,0.45 -1,1zM5.99,4.58c-0.39,-0.39 -1.03,-0.39 -1.41,0 -0.39,0.39 -0.39,1.03 0,1.41l1.06,1.06c0.39,0.39 1.03,0.39 1.41,0s0.39,-1.03 0,-1.41L5.99,4.58zM18.36,16.95c-0.39,-0.39 -1.03,-0.39 -1.41,0 -0.39,0.39 -0.39,1.03 0,1.41l1.06,1.06c0.39,0.39 1.03,0.39 1.41,0 0.39,-0.39 0.39,-1.03 0,-1.41l-1.06,-1.06zM19.42,5.99c0.39,-0.39 0.39,-1.03 0,-1.41 -0.39,-0.39 -1.03,-0.39 -1.41,0l-1.06,1.06c-0.39,0.39 -0.39,1.03 0,1.41s1.03,0.39 1.41,0l1.06,-1.06zM7.05,18.36c0.39,-0.39 0.39,-1.03 0,-1.41 -0.39,-0.39 -1.03,-0.39 -1.41,0l-1.06,1.06c-0.39,0.39 -0.39,1.03 0,1.41s1.03,0.39 1.41,0l1.06,-1.06z") }
val Icons.Filled.LightMode: ImageVector get() = _lightMode

private val _menuBook by lazy { buildMaterialIcon("MenuBook", "M21,5c-1.11,-0.35 -2.33,-0.5 -3.5,-0.5 -1.95,0 -4.05,0.4 -5.5,1.5 -1.45,-1.1 -3.55,-1.5 -5.5,-1.5S2.45,4.9 1,6v14.65c0,0.25 0.25,0.5 0.5,0.5 0.1,0 0.15,-0.05 0.25,-0.05C3.1,20.45 5.05,20 6.5,20c1.95,0 4.05,0.4 5.5,1.5 1.35,-0.85 3.8,-1.5 5.5,-1.5 1.65,0 3.35,0.3 4.75,1.05 0.1,0.05 0.15,0.05 0.25,0.05 0.25,0 0.5,-0.25 0.5,-0.5V6c-0.6,-0.45 -1.25,-0.75 -2,-1zM21,18.5c-1.1,-0.35 -2.3,-0.5 -3.5,-0.5 -1.7,0 -4.15,0.65 -5.5,1.5V8c1.35,-0.85 3.8,-1.5 5.5,-1.5 1.2,0 2.4,0.15 3.5,0.5v11.5z") }
val Icons.Filled.MenuBook: ImageVector get() = _menuBook

private val _northEast by lazy { buildMaterialIcon("NorthEast", "M9,5v2h6.59L4,18.59L5.41,20L17,8.41V15h2V5H9z") }
val Icons.Filled.NorthEast: ImageVector get() = _northEast

private val _payments by lazy { buildMaterialIcon("Payments", "M19,14V6c0,-1.1 -0.9,-2 -2,-2H3c-1.1,0 -2,0.9 -2,2v8c0,1.1 0.9,2 2,2h14c1.1,0 2,-0.9 2,-2zM17,14H3V6h14v8zM10,7c-1.66,0 -3,1.34 -3,3s1.34,3 3,3 3,-1.34 3,-3 -1.34,-3 -3,-3zM23,7v11c0,1.1 -0.9,2 -2,2H4v-2h17V7h2z") }
val Icons.Filled.Payments: ImageVector get() = _payments

private val _people by lazy { buildMaterialIcon("People", "M16,11c1.66,0 2.99,-1.34 2.99,-3S17.66,5 16,5c-1.66,0 -3,1.34 -3,3s1.34,3 3,3zM8,11c1.66,0 2.99,-1.34 2.99,-3S9.66,5 8,5C6.34,5 5,6.34 5,8s1.34,3 3,3zM8,13c-2.33,0 -7,1.17 -7,3.5V19h14v-2.5c0,-2.33 -4.67,-3.5 -7,-3.5zM16,13c-0.29,0 -0.62,0.02 -0.97,0.05 1.16,0.84 1.97,1.97 1.97,3.45V19h6v-2.5c0,-2.33 -4.67,-3.5 -7,-3.5z") }
val Icons.Filled.People: ImageVector get() = _people

private val _personAdd by lazy { buildMaterialIcon("PersonAdd", "M15,12c2.21,0 4,-1.79 4,-4s-1.79,-4 -4,-4 -4,1.79 -4,4 1.79,4 4,4zM6,10V7H4v3H1v2h3v3h2v-3h3v-2H6zM15,14c-2.67,0 -8,1.34 -8,4v2h16v-2c0,-2.66 -5.33,-4 -8,-4z") }
val Icons.Filled.PersonAdd: ImageVector get() = _personAdd

private val _pictureAsPdf by lazy { buildMaterialIcon("PictureAsPdf", "M20,2H8c-1.1,0 -2,0.9 -2,2v12c0,1.1 0.9,2 2,2h12c1.1,0 2,-0.9 2,-2V4c0,-1.1 -0.9,-2 -2,-2zM11.5,9.5c0,0.83 -0.67,1.5 -1.5,1.5H9v2H7.5V7H10c0.83,0 1.5,0.67 1.5,1.5v1zM16.5,11.5c0,0.83 -0.67,1.5 -1.5,1.5h-2.5V7H15c0.83,0 1.5,0.67 1.5,1.5v3zM20.5,8.5H19v1h1.5V11H19v2h-1.5V7h3v1.5zM9,9.5h1v-1H9v1zM4,6H2v14c0,1.1 0.9,2 2,2h14v-2H4V6zM14,11.5h1v-3h-1v3z") }
val Icons.Filled.PictureAsPdf: ImageVector get() = _pictureAsPdf

private val _public by lazy { buildMaterialIcon("Public", "M12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2zM11,19.93c-3.95,-0.49 -7,-3.85 -7,-7.93 0,-0.62 0.08,-1.21 0.21,-1.79L9,15v1c0,1.1 0.9,2 2,2v1.93zM17.9,17.39c-0.26,-0.81 -1,-1.39 -1.9,-1.39h-1v-3c0,-0.55 -0.45,-1 -1,-1H8v-2h2c0.55,0 1,-0.45 1,-1V7h2c1.1,0 2,-0.9 2,-2v-0.41c2.93,1.19 5,4.06 5,7.41 0,2.08 -0.8,3.97 -2.1,5.39z") }
val Icons.Filled.Public: ImageVector get() = _public

private val _receipt by lazy { buildMaterialIcon("Receipt", "M18,17H6v-2h12v2zM18,13H6v-2h12v2zM18,9H6V7h12v2zM3,22l1.5,-1.5L6,22l1.5,-1.5L9,22l1.5,-1.5L12,22l1.5,-1.5L15,22l1.5,-1.5L18,22l1.5,-1.5L21,22V2l-1.5,1.5L18,2l-1.5,1.5L15,2l-1.5,1.5L12,2l-1.5,1.5L9,2 7.5,3.5 6,2 4.5,3.5 3,2v20z") }
val Icons.Filled.Receipt: ImageVector get() = _receipt

private val _receiptLong by lazy { buildMaterialIcon("ReceiptLong", "M19.5,3.5L18,2l-1.5,1.5L15,2l-1.5,1.5L12,2l-1.5,1.5L9,2L7.5,3.5L6,2v14H3v3c0,1.66 1.34,3 3,3h12c1.66,0 3,-1.34 3,-3V2L19.5,3.5zM15,20H6c-0.55,0 -1,-0.45 -1,-1v-1h10V20zM19,19c0,0.55 -0.45,1 -1,1s-1,-0.45 -1,-1v-3H8V5h11V19zM9,7h6v2H9V7zM16,7h2v2h-2V7zM9,10h6v2H9V10zM16,10h2v2h-2V10z") }
val Icons.Filled.ReceiptLong: ImageVector get() = _receiptLong

private val _save by lazy { buildMaterialIcon("Save", "M17,3H5c-1.11,0 -2,0.9 -2,2v14c0,1.1 0.89,2 2,2h14c1.1,0 2,-0.9 2,-2V7l-4,-4zM12,19c-1.66,0 -3,-1.34 -3,-3s1.34,-3 3,-3 3,1.34 3,3 -1.34,3 -3,3zM15,9H5V5h10v4z") }
val Icons.Filled.Save: ImageVector get() = _save

private val _schedule by lazy { buildMaterialIcon("Schedule", "M11.99,2C6.47,2 2,6.48 2,12s4.47,10 9.99,10C17.52,22 22,17.52 22,12S17.52,2 11.99,2zM12,20c-4.42,0 -8,-3.58 -8,-8s3.58,-8 8,-8 8,3.58 8,8 -3.58,8 -8,8zM12.5,7H11v6l5.25,3.15 0.75,-1.23 -4.5,-2.67z") }
val Icons.Filled.Schedule: ImageVector get() = _schedule

private val _southWest by lazy { buildMaterialIcon("SouthWest", "M15,19v-2H8.41L20,5.41L18.59,4L7,15.59V9H5v10H15z") }
val Icons.Filled.SouthWest: ImageVector get() = _southWest

private val _storefront by lazy { buildMaterialIcon("Storefront", "M21.9,8.89l-1.05,-4.37c-0.22,-0.9 -1,-1.52 -1.91,-1.52H5.05c-0.9,0 -1.69,0.63 -1.9,1.52L2.1,8.89c-0.24,1.02 -0.02,2.06 0.62,2.88 0.08,0.11 0.19,0.19 0.28,0.29V19c0,1.1 0.9,2 2,2h14c1.1,0 2,-0.9 2,-2v-6.94c0.09,-0.09 0.2,-0.18 0.28,-0.28 0.64,-0.82 0.87,-1.87 0.62,-2.89zM18.91,4.99l1.05,4.37c0.1,0.42 0.01,0.84 -0.25,1.17 -0.14,0.18 -0.44,0.47 -0.94,0.47 -0.61,0 -1.14,-0.49 -1.21,-1.14L16.98,5l1.93,-0.01zM13,5h1.96l0.54,4.52c0.05,0.39 -0.07,0.78 -0.33,1.07 -0.22,0.26 -0.54,0.41 -0.95,0.41 -0.67,0 -1.22,-0.59 -1.22,-1.31V5zM8.49,9.52L9.04,5H11v4.69c0,0.72 -0.55,1.31 -1.29,1.31 -0.34,0 -0.65,-0.15 -0.89,-0.41 -0.25,-0.29 -0.37,-0.68 -0.33,-1.07zM4.04,9.36L5.05,5h1.97l-0.58,4.86c-0.08,0.65 -0.6,1.14 -1.21,1.14 -0.49,0 -0.8,-0.29 -0.93,-0.47 -0.27,-0.32 -0.36,-0.75 -0.26,-1.17zM5,19v-6.03c0.08,0.01 0.15,0.03 0.23,0.03 0.87,0 1.66,-0.36 2.24,-0.95 0.6,0.6 1.4,0.95 2.31,0.95 0.87,0 1.65,-0.36 2.23,-0.93 0.59,0.57 1.39,0.93 2.29,0.93 0.84,0 1.64,-0.35 2.24,-0.95 0.58,0.59 1.37,0.95 2.24,0.95 0.08,0 0.15,-0.02 0.23,-0.03V19H5z") }
val Icons.Filled.Storefront: ImageVector get() = _storefront

private val _tableChart by lazy { buildMaterialIcon("TableChart", "M10,10.02h5V21h-5V10.02zM17,21h3c1.1,0 2,-0.9 2,-2v-9h-5v11zM20,3H5c-1.1,0 -2,0.9 -2,2v3h19V5c0,-1.1 -0.9,-2 -2,-2zM3,19c0,1.1 0.9,2 2,2h3V10H3v9z") }
val Icons.Filled.TableChart: ImageVector get() = _tableChart

private val _transform by lazy { buildMaterialIcon("Transform", "M22,18v-2H8V4h2L7,1 4,4h2v2H2v2h4v8c0,1.1 0.9,2 2,2h8v2h-2l3,3 3,-3h-2v-2h4zM10,8h6v6h2V8c0,-1.1 -0.9,-2 -2,-2h-6v2z") }
val Icons.Filled.Transform: ImageVector get() = _transform

private val _undo by lazy { buildMaterialIcon("Undo", "M12.5,8c-2.65,0 -5.05,0.99 -6.9,2.6L2,7v9h9l-3.62,-3.62c1.39,-1.16 3.16,-1.88 5.12,-1.88 3.54,0 6.55,2.31 7.6,5.5l2.37,-0.78C21.08,11.03 17.15,8 12.5,8z") }
val Icons.Filled.Undo: ImageVector get() = _undo

private val _upload by lazy { buildMaterialIcon("Upload", "M5,20h14v-2H5v2zM5,10h4v6h6v-6h4l-7,-7 -7,7z") }
val Icons.Filled.Upload: ImageVector get() = _upload

private val _uploadFile by lazy { buildMaterialIcon("UploadFile", "M14,2H6c-1.1,0 -1.99,0.9 -1.99,2L4,20c0,1.1 0.89,2 1.99,2H18c1.1,0 2,-0.9 2,-2V8l-6,-6zM18,20H6V4h7v5h5v11zM8,15.01l1.41,1.41L11,14.84V19h2v-4.16l1.59,1.59L16,15.01 12.01,11 8,15.01z") }
val Icons.Filled.UploadFile: ImageVector get() = _uploadFile

private val _verified by lazy { buildMaterialIcon("Verified", "M23,12l-2.44,-2.79 0.34,-3.69 -3.61,-0.82 -1.89,-3.2L12,2.96 8.6,1.5 6.71,4.69 3.1,5.5 3.44,9.2 1,12l2.44,2.79 -0.34,3.7 3.61,0.82L8.6,22.5l3.4,-1.47 3.4,1.46 1.89,-3.19 3.61,-0.82 -0.34,-3.69L23,12zM10.09,16.72l-3.8,-3.81 1.48,-1.48 2.32,2.33 5.85,-5.87 1.48,1.48 -7.33,7.35z") }
val Icons.Filled.Verified: ImageVector get() = _verified

private val _adminPanelSettings by lazy { buildMaterialIcon("AdminPanelSettings", "M17,11c0.34,0 0.67,0.04 1,0.09V6.27L10.5,3 3,6.27v4.91c0,4.54 3.2,8.79 7.5,9.82 0.55,-0.13 1.08,-0.32 1.6,-0.55C11.41,19.47 11,18.28 11,17c0,-3.31 2.69,-6 6,-6zM17,13c-2.21,0 -4,1.79 -4,4s1.79,4 4,4 4,-1.79 4,-4 -1.79,-4 -4,-4zM17,14.38c0.62,0 1.12,0.51 1.12,1.12s-0.51,1.12 -1.12,1.12 -1.12,-0.51 -1.12,-1.12 0.5,-1.12 1.12,-1.12zM17,19.75c-0.93,0 -1.74,-0.46 -2.24,-1.17 0.05,-0.72 1.51,-1.08 2.24,-1.08 0.73,0 2.19,0.36 2.24,1.08 -0.5,0.71 -1.31,1.17 -2.24,1.17z") }
val Icons.Filled.AdminPanelSettings: ImageVector get() = _adminPanelSettings

private val _checklist by lazy { buildMaterialIcon("Checklist", "M22,7h-9v2h9V7zM22,15h-9v2h9v-2zM5.54,11L2,7.46l1.41,-1.41 2.12,2.12 4.24,-4.24 1.41,1.41L5.54,11zM5.54,19L2,15.46l1.41,-1.41 2.12,2.12 4.24,-4.24 1.41,1.41L5.54,19z") }
val Icons.Filled.Checklist: ImageVector get() = _checklist

private val _cloudDone by lazy { buildMaterialIcon("CloudDone", "M19.35,10.04C18.67,6.59 15.64,4 12,4 9.11,4 6.6,5.64 5.35,8.04 2.34,8.36 0,10.91 0,14c0,3.31 2.69,6 6,6h13c2.76,0 5,-2.24 5,-5 0,-2.64 -2.05,-4.78 -4.65,-4.96zM10,17l-3.5,-3.5 1.41,-1.41L10,14.17 15.18,9l1.41,1.41L10,17z") }
val Icons.Filled.CloudDone: ImageVector get() = _cloudDone

private val _cloudOff by lazy { buildMaterialIcon("CloudOff", "M19.35,10.04C18.67,6.59 15.64,4 12,4c-1.48,0 -2.85,0.43 -4.01,1.17l1.46,1.46C10.21,6.23 11.08,6 12,6c3.04,0 5.5,2.46 5.5,5.5v0.5H19c1.66,0 3,1.34 3,3 0,1.13 -0.64,2.11 -1.56,2.62l1.45,1.45C23.16,18.16 24,16.68 24,15c0,-2.64 -2.05,-4.78 -4.65,-4.96zM3,5.27l2.75,2.74C2.56,8.15 0,10.77 0,14c0,3.31 2.69,6 6,6h11.73l2,2L21,20.73 4.27,4 3,5.27zM7.73,10l8,8H6c-2.21,0 -4,-1.79 -4,-4s1.79,-4 4,-4h1.73z") }
val Icons.Filled.CloudOff: ImageVector get() = _cloudOff

private val _cloudSync by lazy { buildMaterialIcon("CloudSync", "M19.35,10.04C18.67,6.59 15.64,4 12,4 9.11,4 6.6,5.64 5.35,8.04 2.34,8.36 0,10.91 0,14c0,3.31 2.69,6 6,6h13c2.76,0 5,-2.24 5,-5 0,-2.64 -2.05,-4.78 -4.65,-4.96zM16,13h-3v3h-2v-3H8l4,-4 4,4z") }
val Icons.Filled.CloudSync: ImageVector get() = _cloudSync

private val _localShipping by lazy { buildMaterialIcon("LocalShipping", "M20,8h-3V4H3c-1.1,0 -2,0.9 -2,2v11h2c0,1.66 1.34,3 3,3s3,-1.34 3,-3h6c0,1.66 1.34,3 3,3s3,-1.34 3,-3h2v-5l-3,-4zM6,18.5c-0.83,0 -1.5,-0.67 -1.5,-1.5s0.67,-1.5 1.5,-1.5 1.5,0.67 1.5,1.5 -0.67,1.5 -1.5,1.5zM19.5,9.5l1.96,2.5H17V9.5h2.5zM18,18.5c-0.83,0 -1.5,-0.67 -1.5,-1.5s0.67,-1.5 1.5,-1.5 1.5,0.67 1.5,1.5 -0.67,1.5 -1.5,1.5z") }
val Icons.Filled.LocalShipping: ImageVector get() = _localShipping

private val _logout by lazy { buildMaterialIcon("Logout", "M17,7l-1.41,1.41L18.17,11H8v2h10.17l-2.58,2.58L17,17l5,-5zM4,5h8V3H4c-1.1,0 -2,0.9 -2,2v14c0,1.1 0.9,2 2,2h8v-2H4V5z") }
val Icons.Filled.Logout: ImageVector get() = _logout

private val _security by lazy { buildMaterialIcon("Security", "M12,1L3,5v6c0,5.55 3.84,10.74 9,12 5.16,-1.26 9,-6.45 9,-12V5l-9,-4zM12,11.99h7c-0.53,4.12 -3.28,7.79 -7,8.94V12H5V6.3l7,-3.11v8.8z") }
val Icons.Filled.Security: ImageVector get() = _security

private val _sync by lazy { buildMaterialIcon("Sync", "M12,4V1L8,5l4,4V6c3.31,0 6,2.69 6,6 0,1.01 -0.25,1.97 -0.7,2.8l1.46,1.46C19.54,15.03 20,13.57 20,12c0,-4.42 -3.58,-8 -8,-8zM12,18c-3.31,0 -6,-2.69 -6,-6 0,-1.01 0.25,-1.97 0.7,-2.8L5.24,7.74C4.46,8.97 4,10.43 4,12c0,4.42 3.58,8 8,8v3l4,-4 -4,-4v3z") }
val Icons.Filled.Sync: ImageVector get() = _sync

private val _key by lazy { buildMaterialIcon("Key", "M12.65,10C11.83,7.67 9.61,6 7,6c-3.31,0 -6,2.69 -6,6s2.69,6 6,6c2.61,0 4.83,-1.67 5.65,-4H17v4h4v-4h2v-4H12.65zM7,14c-1.1,0 -2,-0.9 -2,-2s0.9,-2 2,-2 2,0.9 2,2 -0.9,2 -2,2z") }
val Icons.Filled.Key: ImageVector get() = _key

private val _remove by lazy { buildMaterialIcon("Remove", "M19,13H5v-2h14v2z") }
val Icons.Filled.Remove: ImageVector get() = _remove

private val _removeCircle by lazy { buildMaterialIcon("RemoveCircle", "M12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2zM17,13H7v-2h10v2z") }
val Icons.Filled.RemoveCircle: ImageVector get() = _removeCircle

private val _tune by lazy { buildMaterialIcon("Tune", "M3,17v2h6v-2H3zM3,5v2h10V5H3zM13,21v-2h8v-2h-8v-2h-2v6H13zM7,9v2H3v2h4v2h2V9H7zM21,13v-2H11v2h10zM17,9v-2h4V5h-4V3h-2v6H17z") }
val Icons.Filled.Tune: ImageVector get() = _tune

