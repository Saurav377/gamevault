using Microsoft.AspNetCore.Mvc;

namespace GameVault.Controllers;

public class SettingsController : Controller
{
    public IActionResult Index() => View();
}
