
using GameVault.Services;
using GameVault.ViewModels;
using Microsoft.AspNetCore.Mvc;

namespace GameVault.Controllers;

public class GamesController : Controller
{
    private readonly RawgService _rawgService;

    public GamesController(RawgService rawgService)
    {
        _rawgService = rawgService;
    }

    [HttpGet]
    public async Task<IActionResult> Search(string query)
    {
        if (string.IsNullOrWhiteSpace(query))
            return Json(new List<RawgGame>());

        var games = await _rawgService.SearchGamesAsync(query);

        return Json(games);
    }


    [HttpGet]
    public async Task<IActionResult> SearchPage(string? query)
    {
        var viewModel = new GameSearchViewModel
        {
            Query = query ?? string.Empty
        };

        if (!string.IsNullOrWhiteSpace(query))
        {
            viewModel.Results =
                await _rawgService.SearchGamesAsync(query);
        }

        return View(viewModel);
    }

}
